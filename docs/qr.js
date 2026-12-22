/**
 * Minimal, zero-dependency QR Code generator (ISO/IEC 18004, Byte mode, ECC Level M)
 * Versions 1–8 supported (up to 152 UTF-8 bytes — plenty for UPI payment URIs).
 * Renders crisp high-contrast QR codes locally onto a <canvas> with zero external requests.
 */
(function (global) {
  "use strict";

  // Version table for ECC Level M: [totalCodewords, ecCodewordsPerBlock, numBlocksGroup1, dataCodewordsGroup1, numBlocksGroup2, dataCodewordsGroup2, alignmentCoords]
  var VERSION_TABLE_M = {
    1:  [26,  10, 1, 16, 0,  0, []],
    2:  [44,  16, 1, 28, 0,  0, [6, 18]],
    3:  [70,  26, 1, 44, 0,  0, [6, 22]],
    4:  [100, 18, 2, 32, 0,  0, [6, 26]],
    5:  [134, 24, 2, 43, 0,  0, [6, 30]],
    6:  [172, 16, 4, 27, 0,  0, [6, 34]],
    7:  [196, 18, 4, 31, 0,  0, [6, 22, 38]],
    8:  [242, 22, 2, 38, 2, 39, [6, 24, 42]]
  };

  // GF(256) log/exp tables with primitive polynomial 0x11d
  var EXP = new Array(512);
  var LOG = new Array(256);
  (function initGF() {
    var x = 1;
    for (var i = 0; i < 255; i++) {
      EXP[i] = x;
      LOG[x] = i;
      x <<= 1;
      if (x & 0x100) x ^= 0x11d;
    }
    for (var j = 255; j < 512; j++) {
      EXP[j] = EXP[j - 255];
    }
  })();

  function gfMul(a, b) {
    if (a === 0 || b === 0) return 0;
    return EXP[LOG[a] + LOG[b]];
  }

  function polyMul(p, q) {
    var r = new Array(p.length + q.length - 1).fill(0);
    for (var i = 0; i < p.length; i++) {
      for (var j = 0; j < q.length; j++) {
        r[i + j] ^= gfMul(p[i], q[j]);
      }
    }
    return r;
  }

  function rsGeneratorPoly(degree) {
    var poly = [1];
    for (var i = 0; i < degree; i++) {
      poly = polyMul(poly, [1, EXP[i]]);
    }
    return poly;
  }

  function rsRemainder(data, ecCount) {
    var gen = rsGeneratorPoly(ecCount);
    var res = data.slice();
    for (var i = 0; i < ecCount; i++) res.push(0);
    for (var j = 0; j < data.length; j++) {
      var factor = res[j];
      if (factor !== 0) {
        for (var k = 0; k < gen.length; k++) {
          res[j + k] ^= gfMul(gen[k], factor);
        }
      }
    }
    return res.slice(data.length);
  }

  function utf8Bytes(str) {
    if (typeof TextEncoder !== "undefined") {
      return Array.from(new TextEncoder().encode(str));
    }
    var out = [];
    for (var i = 0; i < str.length; i++) {
      var c = str.charCodeAt(i);
      if (c < 0x80) out.push(c);
      else if (c < 0x800) out.push(0xc0 | (c >> 6), 0x80 | (c & 0x3f));
      else out.push(0xe0 | (c >> 12), 0x80 | ((c >> 6) & 0x3f), 0x80 | (c & 0x3f));
    }
    return out;
  }

  function pickVersion(byteLen) {
    for (var v = 1; v <= 8; v++) {
      var spec = VERSION_TABLE_M[v];
      var dataCodewords = spec[2] * spec[3] + spec[4] * spec[5];
      // Header: 4 bits mode + 8 bits length (versions 1..9) + 4 bits terminator = max 2 bytes overhead
      var maxBytes = dataCodewords - 2;
      if (byteLen <= maxBytes) return v;
    }
    throw new Error("QR payload too long for versions 1–8 (" + byteLen + " bytes)");
  }

  function buildCodewords(bytes, version) {
    var spec = VERSION_TABLE_M[version];
    var ecPerBlock = spec[1];
    var g1Count = spec[2], g1Len = spec[3];
    var g2Count = spec[4], g2Len = spec[5];
    var totalDataCw = g1Count * g1Len + g2Count * g2Len;

    var bits = [];
    function pushBits(val, len) {
      for (var i = len - 1; i >= 0; i--) bits.push((val >> i) & 1);
    }

    // Byte mode indicator (0100) + 8-bit length
    pushBits(0x4, 4);
    pushBits(bytes.length, 8);
    for (var i = 0; i < bytes.length; i++) pushBits(bytes[i], 8);

    // Terminator (up to 4 zero bits)
    var maxBits = totalDataCw * 8;
    var term = Math.min(4, maxBits - bits.length);
    for (var t = 0; t < term; t++) bits.push(0);
    while (bits.length % 8 !== 0) bits.push(0);

    var data = [];
    for (var b = 0; b < bits.length; b += 8) {
      var byte = 0;
      for (var k = 0; k < 8; k++) byte = (byte << 1) | bits[b + k];
      data.push(byte);
    }

    var pad = [0xec, 0x11];
    var pi = 0;
    while (data.length < totalDataCw) {
      data.push(pad[pi++ % 2]);
    }

    // Split into blocks and compute RS EC codewords
    var dataBlocks = [];
    var ecBlocks = [];
    var offset = 0;
    for (var c1 = 0; c1 < g1Count; c1++) {
      var blk1 = data.slice(offset, offset + g1Len);
      offset += g1Len;
      dataBlocks.push(blk1);
      ecBlocks.push(rsRemainder(blk1, ecPerBlock));
    }
    for (var c2 = 0; c2 < g2Count; c2++) {
      var blk2 = data.slice(offset, offset + g2Len);
      offset += g2Len;
      dataBlocks.push(blk2);
      ecBlocks.push(rsRemainder(blk2, ecPerBlock));
    }

    // Interleave data codewords then EC codewords
    var result = [];
    var maxDataLen = Math.max(g1Len, g2Len);
    for (var di = 0; di < maxDataLen; di++) {
      for (var bi = 0; bi < dataBlocks.length; bi++) {
        if (di < dataBlocks[bi].length) result.push(dataBlocks[bi][di]);
      }
    }
    for (var ei = 0; ei < ecPerBlock; ei++) {
      for (var bj = 0; bj < ecBlocks.length; bj++) {
        result.push(ecBlocks[bj][ei]);
      }
    }
    return result;
  }

  function createMatrix(size) {
    var m = new Array(size);
    var res = new Array(size);
    for (var r = 0; r < size; r++) {
      m[r] = new Array(size).fill(0);
      res[r] = new Array(size).fill(false);
    }
    return { m: m, res: res };
  }

  function setModule(ctx, r, c, dark, reserve) {
    if (r < 0 || c < 0 || r >= ctx.m.length || c >= ctx.m.length) return;
    ctx.m[r][c] = dark ? 1 : 0;
    if (reserve) ctx.res[r][c] = true;
  }

  function drawFinder(ctx, r0, c0) {
    for (var r = -1; r <= 7; r++) {
      for (var c = -1; c <= 7; c++) {
        var inOuter = r >= 0 && r <= 6 && c >= 0 && c <= 6;
        var isDark = inOuter && (
          r === 0 || r === 6 || c === 0 || c === 6 ||
          (r >= 2 && r <= 4 && c >= 2 && c <= 4)
        );
        setModule(ctx, r0 + r, c0 + c, isDark, true);
      }
    }
  }

  function drawAlignment(ctx, cr, cc) {
    for (var r = -2; r <= 2; r++) {
      for (var c = -2; c <= 2; c++) {
        var isDark = Math.abs(r) === 2 || Math.abs(c) === 2 || (r === 0 && c === 0);
        setModule(ctx, cr + r, cc + c, isDark, true);
      }
    }
  }

  function drawFormatInfo(ctx, mask) {
    // ECC Level M = 00
    var data = (0x0 << 3) | mask;
    var rem = data << 10;
    var gen = 0x537;
    for (var i = 14; i >= 10; i--) {
      if ((rem >> i) & 1) rem ^= (gen << (i - 10));
    }
    var bits = ((data << 10) | rem) ^ 0x5412;
    var size = ctx.m.length;

    for (var k = 0; k <= 5; k++) setModule(ctx, 8, k, (bits >> (14 - k)) & 1, true);
    setModule(ctx, 8, 7, (bits >> 8) & 1, true);
    setModule(ctx, 8, 8, (bits >> 7) & 1, true);
    setModule(ctx, 7, 8, (bits >> 6) & 1, true);
    for (var m = 0; m <= 5; m++) setModule(ctx, 5 - m, 8, (bits >> (5 - m)) & 1, true);

    for (var p = 0; p <= 6; p++) setModule(ctx, size - 1 - p, 8, (bits >> (14 - p)) & 1, true);
    for (var q = 0; q <= 7; q++) setModule(ctx, 8, size - 8 + q, (bits >> (7 - q)) & 1, true);
  }

  function drawVersionInfo(ctx, version) {
    if (version < 7) return;
    var rem = version << 12;
    var gen = 0x1f25;
    for (var i = 17; i >= 12; i--) {
      if ((rem >> i) & 1) rem ^= (gen << (i - 12));
    }
    var bits = (version << 12) | rem;
    var size = ctx.m.length;
    for (var k = 0; k < 18; k++) {
      var dark = (bits >> k) & 1;
      var a = Math.floor(k / 3);
      var b = (k % 3) + size - 11;
      setModule(ctx, a, b, dark, true);
      setModule(ctx, b, a, dark, true);
    }
  }

  function maskFn(mask, r, c) {
    switch (mask) {
      case 0: return (r + c) % 2 === 0;
      case 1: return r % 2 === 0;
      case 2: return c % 3 === 0;
      case 3: return (r + c) % 3 === 0;
      case 4: return (Math.floor(r / 2) + Math.floor(c / 3)) % 2 === 0;
      case 5: return ((r * c) % 2) + ((r * c) % 3) === 0;
      case 6: return (((r * c) % 2) + ((r * c) % 3)) % 2 === 0;
      case 7: return (((r + c) % 2) + ((r * c) % 3)) % 2 === 0;
      default: return false;
    }
  }

  function penaltyScore(m) {
    var n = m.length;
    var score = 0;
    // Rule 1: runs >= 5
    for (var r = 0; r < n; r++) {
      var run = 1;
      for (var c = 1; c < n; c++) {
        if (m[r][c] === m[r][c - 1]) {
          run++;
        } else {
          if (run >= 5) score += 3 + (run - 5);
          run = 1;
        }
      }
      if (run >= 5) score += 3 + (run - 5);
    }
    for (var c2 = 0; c2 < n; c2++) {
      var run2 = 1;
      for (var r2 = 1; r2 < n; r2++) {
        if (m[r2][c2] === m[r2 - 1][c2]) {
          run2++;
        } else {
          if (run2 >= 5) score += 3 + (run2 - 5);
          run2 = 1;
        }
      }
      if (run2 >= 5) score += 3 + (run2 - 5);
    }
    // Rule 2: 2x2 blocks
    for (var r3 = 0; r3 < n - 1; r3++) {
      for (var c3 = 0; c3 < n - 1; c3++) {
        var v = m[r3][c3];
        if (v === m[r3][c3 + 1] && v === m[r3 + 1][c3] && v === m[r3 + 1][c3 + 1]) {
          score += 3;
        }
      }
    }
    // Rule 4: dark balance
    var darkCount = 0;
    for (var r4 = 0; r4 < n; r4++) {
      for (var c4 = 0; c4 < n; c4++) darkCount += m[r4][c4];
    }
    var ratio = Math.abs((darkCount * 100) / (n * n) - 50);
    score += Math.floor(ratio / 5) * 10;
    return score;
  }

  function encode(text) {
    var bytes = utf8Bytes(String(text || ""));
    var version = pickVersion(bytes.length);
    var size = version * 4 + 17;
    var codewords = buildCodewords(bytes, version);
    var spec = VERSION_TABLE_M[version];
    var align = spec[6];

    var bits = [];
    for (var i = 0; i < codewords.length; i++) {
      for (var b = 7; b >= 0; b--) bits.push((codewords[i] >> b) & 1);
    }

    function buildWithMask(mask) {
      var ctx = createMatrix(size);
      drawFinder(ctx, 0, 0);
      drawFinder(ctx, 0, size - 7);
      drawFinder(ctx, size - 7, 0);

      for (var ai = 0; ai < align.length; ai++) {
        for (var aj = 0; aj < align.length; aj++) {
          var cr = align[ai], cc = align[aj];
          if ((cr <= 8 && cc <= 8) || (cr <= 8 && cc >= size - 8) || (cr >= size - 8 && cc <= 8)) {
            continue;
          }
          drawAlignment(ctx, cr, cc);
        }
      }

      for (var t = 8; t < size - 8; t++) {
        if (!ctx.res[6][t]) setModule(ctx, 6, t, t % 2 === 0, true);
        if (!ctx.res[t][6]) setModule(ctx, t, 6, t % 2 === 0, true);
      }

      // Dark module
      setModule(ctx, size - 8, 8, true, true);

      // Reserve format info area
      for (var f = 0; f <= 8; f++) {
        ctx.res[8][f] = true;
        ctx.res[f][8] = true;
      }
      for (var f2 = 0; f2 <= 7; f2++) {
        ctx.res[size - 1 - f2][8] = true;
        ctx.res[8][size - 8 + f2] = true;
      }
      if (version >= 7) {
        for (var vi = 0; vi < 6; vi++) {
          for (var vj = 0; vj < 3; vj++) {
            ctx.res[vi][size - 11 + vj] = true;
            ctx.res[size - 11 + vj][vi] = true;
          }
        }
      }

      // Place data bits in zig-zag columns
      var bitIdx = 0;
      var up = true;
      for (var col = size - 1; col >= 1; col -= 2) {
        if (col === 6) col--;
        for (var step = 0; step < size; step++) {
          var row = up ? size - 1 - step : step;
          for (var dc = 0; dc < 2; dc++) {
            var cc2 = col - dc;
            if (!ctx.res[row][cc2]) {
              var bit = bitIdx < bits.length ? bits[bitIdx++] : 0;
              if (maskFn(mask, row, cc2)) bit ^= 1;
              ctx.m[row][cc2] = bit;
            }
          }
        }
        up = !up;
      }

      drawFormatInfo(ctx, mask);
      drawVersionInfo(ctx, version);
      return ctx.m;
    }

    var bestMatrix = null;
    var bestScore = Infinity;
    for (var m = 0; m < 8; m++) {
      var candidate = buildWithMask(m);
      var s = penaltyScore(candidate);
      if (s < bestScore) {
        bestScore = s;
        bestMatrix = candidate;
      }
    }
    return bestMatrix;
  }

  function renderToCanvas(canvas, text, options) {
    var opts = options || {};
    var matrix = encode(text);
    var count = matrix.length;
    var quiet = opts.quietZone != null ? opts.quietZone : 3;
    var displaySize = opts.size || 220;
    var dpr = (global.devicePixelRatio && global.devicePixelRatio > 1) ? Math.min(global.devicePixelRatio, 3) : 2;
    var pxSize = Math.round(displaySize * dpr);
    var totalModules = count + quiet * 2;
    var scale = pxSize / totalModules;

    canvas.width = pxSize;
    canvas.height = pxSize;
    canvas.style.width = displaySize + "px";
    canvas.style.height = displaySize + "px";

    var ctx = canvas.getContext("2d");
    ctx.fillStyle = opts.background || "#FFFFFF";
    ctx.fillRect(0, 0, pxSize, pxSize);
    ctx.fillStyle = opts.foreground || "#111111";

    for (var r = 0; r < count; r++) {
      for (var c = 0; c < count; c++) {
        if (matrix[r][c]) {
          var x = Math.floor((c + quiet) * scale);
          var y = Math.floor((r + quiet) * scale);
          var x2 = Math.floor((c + quiet + 1) * scale);
          var y2 = Math.floor((r + quiet + 1) * scale);
          ctx.fillRect(x, y, x2 - x, y2 - y);
        }
      }
    }
    return matrix;
  }

  global.DakhaleQR = {
    encode: encode,
    renderToCanvas: renderToCanvas
  };
})(typeof window !== "undefined" ? window : globalThis);
