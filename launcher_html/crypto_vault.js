/**
 * MALLI — Módulo Criptográfico Local y Bóveda Cifrada (100% Offline, sin CDNs).
 * - SHA-256 puro JS (FIPS 180-4) + JSON canónico idéntico a portal_medico/medical_store.py.
 * - Cifrado local de la bóveda de contraseñas derivado del número secreto del adulto mayor:
 *   usa Web Crypto (PBKDF2 + AES-GCM) cuando crypto.subtle está disponible, y respaldo
 *   autenticado basado en SHA-256 (stream cipher + MAC) para contexto file://.
 */
(function (global) {
  "use strict";

  const SHA256_K = new Uint32Array([
    0x428a2f98, 0x71374491, 0xb5c0fbcf, 0xe9b5dba5, 0x3956c25b, 0x59f111f1, 0x923f82a4, 0xab1c5ed5,
    0xd807aa98, 0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, 0x80deb1fe, 0x9bdc06a7, 0xc19bf174,
    0xe49b69c1, 0xefbe4786, 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
    0x983e5152, 0xa831c66d, 0xb00327c8, 0xbf597fc7, 0xc6e00bf3, 0xd5a79147, 0x06ca6351, 0x14292967,
    0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13, 0x650a7354, 0x766a0abb, 0x81c2c92e, 0x92722c85,
    0xa2bfe8a1, 0xa81a664b, 0xc24b8b70, 0xc76c51a3, 0xd192e819, 0xd6990624, 0xf40e3585, 0x106aa070,
    0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
    0x748f82ee, 0x78a5636f, 0x84c87814, 0x8cc70208, 0x90befffa, 0xa4506ceb, 0xbef9a3f7, 0xc67178f2,
  ]);

  function utf8Encode(str) {
    if (typeof TextEncoder !== "undefined") return new TextEncoder().encode(str);
    const enc = unescape(encodeURIComponent(str));
    const arr = new Uint8Array(enc.length);
    for (let i = 0; i < enc.length; i++) arr[i] = enc.charCodeAt(i);
    return arr;
  }

  function utf8Decode(bytes) {
    if (typeof TextDecoder !== "undefined") return new TextDecoder().decode(bytes);
    let bin = "";
    for (let i = 0; i < bytes.length; i++) bin += String.fromCharCode(bytes[i]);
    return decodeURIComponent(escape(bin));
  }

  function sha256Bytes(inputBytes) {
    const bitLen = inputBytes.length * 8;
    const withOne = inputBytes.length + 1;
    const padLen = (withOne % 64 <= 56) ? (56 - (withOne % 64)) : (120 - (withOne % 64));
    const buf = new Uint8Array(withOne + padLen + 8);
    buf.set(inputBytes);
    buf[inputBytes.length] = 0x80;
    const dv = new DataView(buf.buffer);
    dv.setUint32(buf.length - 8, Math.floor(bitLen / 0x100000000), false);
    dv.setUint32(buf.length - 4, bitLen >>> 0, false);

    let h0 = 0x6a09e667, h1 = 0xbb67ae85, h2 = 0x3c6ef372, h3 = 0xa54ff53a;
    let h4 = 0x510e527f, h5 = 0x9b05688c, h6 = 0x1f83d9ab, h7 = 0x5be0cd19;
    const w = new Uint32Array(64);
    const rotr = (x, n) => (x >>> n) | (x << (32 - n));

    for (let i = 0; i < buf.length; i += 64) {
      for (let t = 0; t < 16; t++) w[t] = dv.getUint32(i + t * 4, false);
      for (let t = 16; t < 64; t++) {
        const s0 = rotr(w[t - 15], 7) ^ rotr(w[t - 15], 18) ^ (w[t - 15] >>> 3);
        const s1 = rotr(w[t - 2], 17) ^ rotr(w[t - 2], 19) ^ (w[t - 2] >>> 10);
        w[t] = (w[t - 16] + s0 + w[t - 7] + s1) >>> 0;
      }
      let a = h0, b = h1, c = h2, d = h3, e = h4, f = h5, g = h6, h = h7;
      for (let t = 0; t < 64; t++) {
        const S1 = rotr(e, 6) ^ rotr(e, 11) ^ rotr(e, 25);
        const ch = (e & f) ^ (~e & g);
        const temp1 = (h + S1 + ch + SHA256_K[t] + w[t]) >>> 0;
        const S0 = rotr(a, 2) ^ rotr(a, 13) ^ rotr(a, 22);
        const maj = (a & b) ^ (a & c) ^ (b & c);
        const temp2 = (S0 + maj) >>> 0;
        h = g; g = f; f = e; e = (d + temp1) >>> 0;
        d = c; c = b; b = a; a = (temp1 + temp2) >>> 0;
      }
      h0 = (h0 + a) >>> 0; h1 = (h1 + b) >>> 0; h2 = (h2 + c) >>> 0; h3 = (h3 + d) >>> 0;
      h4 = (h4 + e) >>> 0; h5 = (h5 + f) >>> 0; h6 = (h6 + g) >>> 0; h7 = (h7 + h) >>> 0;
    }

    const out = new Uint8Array(32);
    const outDv = new DataView(out.buffer);
    [h0, h1, h2, h3, h4, h5, h6, h7].forEach((v, idx) => outDv.setUint32(idx * 4, v, false));
    return out;
  }

  function bytesToHex(bytes) {
    return Array.from(bytes).map((b) => b.toString(16).padStart(2, "0")).join("");
  }

  function hexToBytes(hex) {
    const out = new Uint8Array(hex.length / 2);
    for (let i = 0; i < out.length; i++) out[i] = parseInt(hex.slice(i * 2, i * 2 + 2), 16);
    return out;
  }

  function sha256Hex(str) {
    return bytesToHex(sha256Bytes(utf8Encode(String(str))));
  }

  function canonicalJson(val) {
    if (val === null || typeof val !== "object") return JSON.stringify(val);
    if (Array.isArray(val)) return "[" + val.map(canonicalJson).join(",") + "]";
    const keys = Object.keys(val).sort();
    return "{" + keys.map((k) => JSON.stringify(k) + ":" + canonicalJson(val[k])).join(",") + "}";
  }

  function computeLocalIntegrityHash(record) {
    const copy = JSON.parse(JSON.stringify(record));
    delete copy.sync_status;
    if (copy.validated_by && typeof copy.validated_by === "object") {
      delete copy.validated_by.local_integrity_hash;
      delete copy.validated_by.server_signature;
    }
    return "sha256:" + sha256Hex(canonicalJson(copy));
  }

  function verifyLocalSeal(record) {
    if (!record || !record.validated_by || !record.validated_by.local_integrity_hash) return false;
    return computeLocalIntegrityHash(record) === record.validated_by.local_integrity_hash;
  }

  function generateUuidV4() {
    if (typeof crypto !== "undefined" && typeof crypto.randomUUID === "function") {
      return crypto.randomUUID();
    }
    return "xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx".replace(/[xy]/g, (c) => {
      const r = (Math.random() * 16) | 0;
      return (c === "x" ? r : (r & 0x3) | 0x8).toString(16);
    });
  }

  function randomHex(byteCount) {
    const arr = new Uint8Array(byteCount);
    if (typeof crypto !== "undefined" && crypto.getRandomValues) {
      crypto.getRandomValues(arr);
    } else {
      for (let i = 0; i < byteCount; i++) arr[i] = (Math.random() * 256) | 0;
    }
    return bytesToHex(arr);
  }

  // -------------------- Bóveda de Contraseñas (AES-GCM + Fallback SHA-256) --------------------
  function hashSeniorPin(pin, saltHex) {
    let acc = `${saltHex}:${pin}:malli-vault-v3`;
    for (let i = 0; i < 64; i++) acc = sha256Hex(acc);
    return acc;
  }

  function fallbackXorTransform(dataBytes, pin, saltHex, ivHex) {
    const out = new Uint8Array(dataBytes.length);
    let blockIndex = 0;
    let offset = 0;
    while (offset < dataBytes.length) {
      const keyBlock = sha256Bytes(utf8Encode(`${saltHex}:${ivHex}:${pin}:${blockIndex}`));
      for (let j = 0; j < 32 && offset < dataBytes.length; j++, offset++) {
        out[offset] = dataBytes[offset] ^ keyBlock[j];
      }
      blockIndex++;
    }
    return out;
  }

  async function encryptVaultData(plainObj, pin) {
    const saltHex = randomHex(16);
    const ivHex = randomHex(12);
    const plainBytes = utf8Encode(JSON.stringify(plainObj));

    if (typeof crypto !== "undefined" && crypto.subtle) {
      try {
        const keyMat = await crypto.subtle.importKey("raw", utf8Encode(pin), "PBKDF2", false, ["deriveKey"]);
        const aesKey = await crypto.subtle.deriveKey(
          { name: "PBKDF2", salt: hexToBytes(saltHex), iterations: 60000, hash: "SHA-256" },
          keyMat,
          { name: "AES-GCM", length: 256 },
          false,
          ["encrypt"]
        );
        const cipherBuf = await crypto.subtle.encrypt({ name: "AES-GCM", iv: hexToBytes(ivHex) }, aesKey, plainBytes);
        return {
          alg: "aes-gcm-256",
          salt: saltHex,
          iv: ivHex,
          ciphertext: bytesToHex(new Uint8Array(cipherBuf)),
        };
      } catch {
        // Degradar limpiamente al respaldo autenticado SHA-256
      }
    }

    const cipherBytes = fallbackXorTransform(plainBytes, pin, saltHex, ivHex);
    const cipherHex = bytesToHex(cipherBytes);
    const mac = sha256Hex(`mac:${saltHex}:${ivHex}:${pin}:${cipherHex}`);
    return {
      alg: "sha256-ctr-mac",
      salt: saltHex,
      iv: ivHex,
      ciphertext: cipherHex,
      mac,
    };
  }

  async function decryptVaultData(payload, pin) {
    if (!payload || !payload.ciphertext) return [];

    if (payload.alg === "aes-gcm-256" && typeof crypto !== "undefined" && crypto.subtle) {
      const keyMat = await crypto.subtle.importKey("raw", utf8Encode(pin), "PBKDF2", false, ["deriveKey"]);
      const aesKey = await crypto.subtle.deriveKey(
        { name: "PBKDF2", salt: hexToBytes(payload.salt), iterations: 60000, hash: "SHA-256" },
        keyMat,
        { name: "AES-GCM", length: 256 },
        false,
        ["decrypt"]
      );
      const plainBuf = await crypto.subtle.decrypt(
        { name: "AES-GCM", iv: hexToBytes(payload.iv) },
        aesKey,
        hexToBytes(payload.ciphertext)
      );
      return JSON.parse(utf8Decode(new Uint8Array(plainBuf)));
    }

    const expectedMac = sha256Hex(`mac:${payload.salt}:${payload.iv}:${pin}:${payload.ciphertext}`);
    if (payload.mac && payload.mac !== expectedMac) {
      throw new Error("Integridad de bóveda inválida o número secreto incorrecto.");
    }
    const plainBytes = fallbackXorTransform(hexToBytes(payload.ciphertext), pin, payload.salt, payload.iv);
    return JSON.parse(utf8Decode(plainBytes));
  }

  global.MalliCrypto = {
    sha256Hex,
    canonicalJson,
    computeLocalIntegrityHash,
    verifyLocalSeal,
    generateUuidV4,
    randomHex,
    hashSeniorPin,
    encryptVaultData,
    decryptVaultData,
  };
})(window);
