import { createHmac } from "node:crypto";

const ALPHABET_BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";

export function decoderBase32(texte: string): Buffer {
  const propre = texte.toUpperCase().replace(/[^A-Z2-7]/g, "");
  const octets: number[] = [];
  let bits = 0;
  let valeur = 0;
  for (const caractere of propre) {
    valeur = (valeur << 5) | ALPHABET_BASE32.indexOf(caractere);
    bits += 5;
    if (bits >= 8) {
      octets.push((valeur >>> (bits - 8)) & 0xff);
      bits -= 8;
    }
  }
  return Buffer.from(octets);
}

/** Code TOTP (RFC 6238) : HMAC-SHA1, pas de 30 secondes, 6 chiffres, comme l'application d'authentification. */
export function codeTotp(secret: string, instant = Date.now(), decalagePas = 0): string {
  const pas = Math.floor(instant / 1000 / 30) + decalagePas;
  const compteur = Buffer.alloc(8);
  compteur.writeBigUInt64BE(BigInt(pas));
  const empreinte = createHmac("sha1", decoderBase32(secret)).update(compteur).digest();
  const position = empreinte[empreinte.length - 1] & 0x0f;
  const nombre = empreinte.readUInt32BE(position) & 0x7fffffff;
  return String(nombre % 1_000_000).padStart(6, "0");
}

/** Un code sûrement faux : le bon code avec son dernier chiffre changé. */
export function codeFaux(secret: string): string {
  const bon = codeTotp(secret);
  const dernier = (Number(bon[5]) + 1) % 10;
  return bon.slice(0, 5) + dernier;
}
