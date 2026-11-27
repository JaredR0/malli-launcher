/**
 * Generador estándar de Códigos QR (ISO/IEC 18004) — 100% Offline, sin dependencias externas.
 * Soporta Modo Byte (UTF-8), Nivel de Corrección L, Versiones 1 a 10 (hasta ~270 bytes)
 * y renderizado seguro SVG vía createElementNS (libre de innerHTML / XSS).
 */
(function (global) {
  "use strict";

  // Tabla ISO/IEC 18004 para Nivel L (Versiones 1..10):
  // [version, totalDataBytes, ecBytesPerBlock, group1Blocks, group1Data, group2Blocks, group2Data, alignCoords]
  const VERSION_SPECS_L = [
    null,
    [1, 19, 7, 1, 19, 0, 0, []],
    [2, 34, 10, 1, 34, 0, 0, [6, 18]],
    [3, 55, 15, 1, 55, 0, 0, [6, 22]],
    [4, 80, 20, 1, 80, 0, 0, [6, 26]],
    [5, 108, 26, 1, 108, 0, 0, [6, 30]],
    [6, 136, 18, 2, 68, 0, 0, [6, 34]],
    [7, 156, 20, 2, 78, 0, 0, [6, 22, 38]],
    [8, 194, 24, 2, 97, 0, 0, [6, 24, 42]],
    [9, 232, 30, 2, 116, 0, 0, [6, 26, 46]],
    [10, 274, 18, 2, 68, 2, 69, [6, 28, 50]],
  ];

  // Tablas GF(256) con polinomio primitivo 0x11D
  const GF_EXP = new Uint8Array(512);
  const GF_LOG = new Uint8Array(256);
  (function initGalois() {
    let x = 1;
    for (let i = 0; i < 255; i++) {
      GF_EXP[i] = x;
      GF_LOG[x] = i;
      x <<= 1;
      if (x & 0x100) x ^= 0x11d;
    }
    for (let i = 255; i < 512; i++) {
      GF_EXP[i] = GF_EXP[i - 255];
    }
  })();

  function gfMul(a, b) {
    if (a === 0 || b === 0) return 0;
    return GF_EXP[GF_LOG[a] + GF_LOG[b]];
  }

  function rsGeneratorPoly(degree) {
    let poly = [1];
    for (let i = 0; i < degree; i++) {
      const next = new Array(poly.length + 1).fill(0);
      const root = GF_EXP[i];
      for (let j = 0; j < poly.length; j++) {
        next[j] ^= poly[j];
        next[j + 1] ^= gfMul(poly[j], root);
      }
      poly = next;
    }
    return poly;
  }

  function rsEncodeBlock(dataBytes, ecCount) {
    const gen = rsGeneratorPoly(ecCount);
    const rem = new Uint8Array(ecCount);
    for (let i = 0; i < dataBytes.length; i++) {
      const factor = dataBytes[i] ^ rem[0];
      for (let j = 0; j < ecCount - 1; j++) {
        rem[j] = rem[j + 1];
      }
      rem[ecCount - 1] = 0;
      if (factor !== 0) {
        for (let j = 0; j < ecCount; j++) {
          rem[j] ^= gfMul(gen[j + 1], factor);
        }
      }
    }
    return rem;
  }

  function utf8Bytes(str) {
    if (typeof TextEncoder !== "undefined") {
      return Array.from(new TextEncoder().encode(str));
    }
    const out = [];
    for (let i = 0; i < str.length; i++) {
      let c = str.charCodeAt(i);
      if (c < 0x80) out.push(c);
      else if (c < 0x800) out.push(0xc0 | (c >> 6), 0x80 | (c & 0x3f));
      else out.push(0xe0 | (c >> 12), 0x80 | ((c >> 6) & 0x3f), 0x80 | (c & 0x3f));
    }
    return out;
  }

  function chooseVersion(byteLen) {
    for (let v = 1; v <= 10; v++) {
      const charCountBits = v <= 9 ? 8 : 16;
      const totalBitsNeeded = 4 + charCountBits + byteLen * 8;
      const capBits = VERSION_SPECS_L[v][1] * 8;
      if (totalBitsNeeded <= capBits) return v;
    }
    throw new Error("El contenido excede la capacidad del QR (máx. ~270 bytes).");
  }

  function buildCodewords(bytes, version) {
    const spec = VERSION_SPECS_L[version];
    const totalDataBytes = spec[1];
    const ecPerBlock = spec[2];
    const g1Blocks = spec[3];
    const g1Data = spec[4];
    const g2Blocks = spec[5];
    const g2Data = spec[6];

    const bits = [];
    const pushBits = (val, len) => {
      for (let i = len - 1; i >= 0; i--) bits.push((val >>> i) & 1);
    };

    // Modo Byte (0100)
    pushBits(0b0100, 4);
    pushBits(bytes.length, version <= 9 ? 8 : 16);
    for (const b of bytes) pushBits(b, 8);

    // Terminador (hasta 4 ceros)
    const maxBits = totalDataBytes * 8;
    const termLen = Math.min(4, maxBits - bits.length);
    for (let i = 0; i < termLen; i++) bits.push(0);
    while (bits.length % 8 !== 0) bits.push(0);

    // Bytes de relleno alternos 0xEC, 0x11
    const data = [];
    for (let i = 0; i < bits.length; i += 8) {
      let b = 0;
      for (let j = 0; j < 8; j++) b = (b << 1) | bits[i + j];
      data.push(b);
    }
    const padBytes = [0xec, 0x11];
    let padIdx = 0;
    while (data.length < totalDataBytes) {
      data.push(padBytes[padIdx % 2]);
      padIdx++;
    }

    // Dividir en bloques y calcular Reed-Solomon
    const dataBlocks = [];
    const ecBlocks = [];
    let offset = 0;
    for (let i = 0; i < g1Blocks; i++) {
      const blk = data.slice(offset, offset + g1Data);
      offset += g1Data;
      dataBlocks.push(blk);
      ecBlocks.push(rsEncodeBlock(blk, ecPerBlock));
    }
    for (let i = 0; i < g2Blocks; i++) {
      const blk = data.slice(offset, offset + g2Data);
      offset += g2Data;
      dataBlocks.push(blk);
      ecBlocks.push(rsEncodeBlock(blk, ecPerBlock));
    }

    // Intercalado de bloques de datos y de corrección de errores
    const result = [];
    const maxDataLen = Math.max(g1Data, g2Data);
    for (let i = 0; i < maxDataLen; i++) {
      for (const blk of dataBlocks) {
        if (i < blk.length) result.push(blk[i]);
      }
    }
    for (let i = 0; i < ecPerBlock; i++) {
      for (const ec of ecBlocks) result.push(ec[i]);
    }
    return result;
  }

  function computeFormatBits(mask) {
    // Nivel L = 01
    const data = (0b01 << 3) | mask;
    let rem = data << 10;
    for (let i = 4; i >= 0; i--) {
      if ((rem >>> (i + 10)) & 1) rem ^= 0x537 << i;
    }
    return ((data << 10) | rem) ^ 0x5412;
  }

  function computeVersionBits(version) {
    let rem = version << 12;
    for (let i = 5; i >= 0; i--) {
      if ((rem >>> (i + 12)) & 1) rem ^= 0x1f25 << i;
    }
    return (version << 12) | rem;
  }

  function createBaseMatrix(version) {
    const size = version * 4 + 17;
    const mat = Array.from({ length: size }, () => new Uint8Array(size));
    const isFunc = Array.from({ length: size }, () => new Uint8Array(size));

    const setFunc = (r, c, dark) => {
      if (r < 0 || c < 0 || r >= size || c >= size) return;
      mat[r][c] = dark ? 1 : 0;
      isFunc[r][c] = 1;
    };

    // Patrones de búsqueda (Finder 7x7 + separador blanco)
    const placeFinder = (row, col) => {
      for (let dr = -1; dr <= 7; dr++) {
        for (let dc = -1; dc <= 7; dc++) {
          const r = row + dr;
          const c = col + dc;
          if (r < 0 || c < 0 || r >= size || c >= size) continue;
          const inOuter = dr >= 0 && dr <= 6 && dc >= 0 && dc <= 6;
          const border = dr === 0 || dr === 6 || dc === 0 || dc === 6;
          const center = dr >= 2 && dr <= 4 && dc >= 2 && dc <= 4;
          setFunc(r, c, inOuter && (border || center));
        }
      }
    };
    placeFinder(0, 0);
    placeFinder(0, size - 7);
    placeFinder(size - 7, 0);

    // Patrones de alineamiento
    const coords = VERSION_SPECS_L[version][7];
    for (const r of coords) {
      for (const c of coords) {
        if (isFunc[r][c]) continue;
        for (let dr = -2; dr <= 2; dr++) {
          for (let dc = -2; dc <= 2; dc++) {
            const dark = Math.max(Math.abs(dr), Math.abs(dc)) !== 1;
            setFunc(r + dr, c + dc, dark);
          }
        }
      }
    }

    // Patrones de temporización (Timing)
    for (let i = 8; i < size - 8; i++) {
      if (!isFunc[6][i]) setFunc(6, i, i % 2 === 0);
      if (!isFunc[i][6]) setFunc(i, 6, i % 2 === 0);
    }

    // Módulo oscuro fijo
    setFunc(size - 8, 8, true);

    // Reservar áreas de información de formato
    for (let i = 0; i <= 8; i++) {
      if (i !== 6) {
        isFunc[8][i] = 1;
        isFunc[i][8] = 1;
      }
    }
    for (let i = size - 8; i < size; i++) {
      isFunc[8][i] = 1;
      isFunc[i][8] = 1;
    }

    // Información de versión (v >= 7)
    if (version >= 7) {
      const vBits = computeVersionBits(version);
      for (let i = 0; i < 18; i++) {
        const bit = (vBits >>> i) & 1;
        const r = Math.floor(i / 3);
        const c = size - 11 + (i % 3);
        setFunc(r, c, bit === 1);
        setFunc(c, r, bit === 1);
      }
    }

    return { size, mat, isFunc };
  }

  function placeDataBits(mat, isFunc, size, codewords) {
    let bitIdx = 0;
    const totalBits = codewords.length * 8;
    let upward = true;

    for (let right = size - 1; right >= 1; right -= 2) {
      if (right === 6) right = 5; // Saltar columna de temporización
      for (let step = 0; step < size; step++) {
        const r = upward ? size - 1 - step : step;
        for (let dx = 0; dx < 2; dx++) {
          const c = right - dx;
          if (!isFunc[r][c]) {
            let dark = 0;
            if (bitIdx < totalBits) {
              dark = (codewords[bitIdx >>> 3] >>> (7 - (bitIdx & 7))) & 1;
              bitIdx++;
            }
            mat[r][c] = dark;
          }
        }
      }
      upward = !upward;
    }
  }

  function maskBit(mask, r, c) {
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

  function writeFormatInfo(mat, size, mask) {
    const bits = computeFormatBits(mask);
    // Alrededor del finder superior izquierdo
    for (let i = 0; i <= 5; i++) mat[8][i] = (bits >>> (14 - i)) & 1;
    mat[8][7] = (bits >>> 8) & 1;
    mat[8][8] = (bits >>> 7) & 1;
    mat[7][8] = (bits >>> 6) & 1;
    for (let i = 0; i <= 5; i++) mat[5 - i][8] = (bits >>> (5 - i)) & 1;

    // Alrededor de los otros dos finders (ISO/IEC 18004 Fig. 25):
    // Superior derecho: bits 7..0 de izq a der; Inferior izquierdo: bits 14..8 de abajo hacia arriba
    for (let i = 0; i < 8; i++) mat[8][size - 1 - i] = (bits >>> i) & 1;
    for (let i = 0; i < 7; i++) mat[size - 1 - i][8] = (bits >>> (14 - i)) & 1;
  }

  function penaltyScore(mat, size) {
    let score = 0;
    // Regla 1: corridas de 5+ módulos iguales
    for (let r = 0; r < size; r++) {
      let run = 1;
      for (let c = 1; c < size; c++) {
        if (mat[r][c] === mat[r][c - 1]) {
          run++;
          if (run === 5) score += 3;
          else if (run > 5) score += 1;
        } else run = 1;
      }
    }
    for (let c = 0; c < size; c++) {
      let run = 1;
      for (let r = 1; r < size; r++) {
        if (mat[r][c] === mat[r - 1][c]) {
          run++;
          if (run === 5) score += 3;
          else if (run > 5) score += 1;
        } else run = 1;
      }
    }
    // Regla 2: bloques 2x2 iguales
    for (let r = 0; r < size - 1; r++) {
      for (let c = 0; c < size - 1; c++) {
        const v = mat[r][c];
        if (v === mat[r][c + 1] && v === mat[r + 1][c] && v === mat[r + 1][c + 1]) {
          score += 3;
        }
      }
    }
    // Regla 4: balance oscuro/claro
    let dark = 0;
    for (let r = 0; r < size; r++) {
      for (let c = 0; c < size; c++) dark += mat[r][c];
    }
    const pct = (dark * 100) / (size * size);
    score += Math.floor(Math.abs(pct - 50) / 5) * 10;
    return score;
  }

  function encodeMatrix(text) {
    const bytes = utf8Bytes(String(text));
    const version = chooseVersion(bytes.length);
    const codewords = buildCodewords(bytes, version);
    const base = createBaseMatrix(version);
    placeDataBits(base.mat, base.isFunc, base.size, codewords);

    let bestMask = 0;
    let bestScore = Infinity;
    let bestMat = null;

    for (let mask = 0; mask < 8; mask++) {
      const candidate = base.mat.map((row) => Uint8Array.from(row));
      for (let r = 0; r < base.size; r++) {
        for (let c = 0; c < base.size; c++) {
          if (!base.isFunc[r][c] && maskBit(mask, r, c)) {
            candidate[r][c] ^= 1;
          }
        }
      }
      writeFormatInfo(candidate, base.size, mask);
      const sc = penaltyScore(candidate, base.size);
      if (sc < bestScore) {
        bestScore = sc;
        bestMask = mask;
        bestMat = candidate;
      }
    }

    return { version, mask: bestMask, size: base.size, modules: bestMat };
  }

  function createQrSvgElement(text, modulePxOrOpts = 5) {
    let modulePx = 5;
    let quiet = 4; // Zona tranquila estándar de 4 módulos
    if (typeof modulePxOrOpts === "number" && Number.isFinite(modulePxOrOpts) && modulePxOrOpts > 0) {
      modulePx = modulePxOrOpts;
    } else if (modulePxOrOpts && typeof modulePxOrOpts === "object") {
      if (typeof modulePxOrOpts.modulePx === "number" && Number.isFinite(modulePxOrOpts.modulePx) && modulePxOrOpts.modulePx > 0) {
        modulePx = modulePxOrOpts.modulePx;
      }
      if (typeof modulePxOrOpts.quiet === "number" && Number.isFinite(modulePxOrOpts.quiet) && modulePxOrOpts.quiet >= 0) {
        quiet = modulePxOrOpts.quiet;
      }
    }
    const qr = encodeMatrix(text);
    const totalMods = qr.size + quiet * 2;
    const dim = totalMods * modulePx;
    const ns = "http://www.w3.org/2000/svg";

    const svg = document.createElementNS(ns, "svg");
    svg.setAttribute("width", String(dim));
    svg.setAttribute("height", String(dim));
    svg.setAttribute("viewBox", `0 0 ${totalMods} ${totalMods}`);
    svg.setAttribute("role", "img");
    svg.setAttribute("aria-label", "Código QR estándar escaneable para Portal Médico MALLI");
    svg.style.display = "block";
    svg.style.maxWidth = "100%";
    svg.style.height = "auto";

    const bg = document.createElementNS(ns, "rect");
    bg.setAttribute("width", String(totalMods));
    bg.setAttribute("height", String(totalMods));
    bg.setAttribute("fill", "#ffffff");
    svg.appendChild(bg);

    let pathData = "";
    for (let r = 0; r < qr.size; r++) {
      for (let c = 0; c < qr.size; c++) {
        if (qr.modules[r][c]) {
          pathData += `M${c + quiet},${r + quiet}h1v1h-1z`;
        }
      }
    }
    const path = document.createElementNS(ns, "path");
    path.setAttribute("d", pathData);
    path.setAttribute("fill", "#0f1f33");
    svg.appendChild(path);

    return { svg, version: qr.version, size: qr.size };
  }

  global.MalliQR = {
    encodeMatrix,
    createQrSvgElement,
  };
})(window);
