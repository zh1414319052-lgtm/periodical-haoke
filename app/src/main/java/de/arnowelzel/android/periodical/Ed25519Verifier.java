/*
 * Pure-Java RFC 8032 Ed25519 Signature Verifier (API 23+ compatible, zero external deps)
 * Copyright (C) 2026 Haoke Community Optimization
 *
 * This code is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package de.arnowelzel.android.periodical;

import androidx.annotation.NonNull;

import java.math.BigInteger;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * Deterministic RFC 8032 Ed25519 signature verifier over exact message bytes.
 * Uses BigInteger + SHA-512 so verification works identically on Android API 23-37 and JVM unit tests.
 */
public final class Ed25519Verifier {
    // Field prime p = 2^255 - 19
    private static final BigInteger P = BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19));
    // Group order L = 2^252 + 27742317777372353535851937790883648493
    private static final BigInteger L = BigInteger.ONE.shiftLeft(252)
            .add(new BigInteger("27742317777372353535851937790883648493"));
    // Curve constant d = -121665 / 121666 mod p
    private static final BigInteger D = BigInteger.valueOf(-121665)
            .multiply(BigInteger.valueOf(121666).modInverse(P)).mod(P);
    // sqrt(-1) mod p = 2^((p - 1) / 4) mod p
    private static final BigInteger I_CONST = BigInteger.valueOf(2)
            .modPow(P.subtract(BigInteger.ONE).shiftRight(2), P);
    // (p + 3) / 8 for square root recovery
    private static final BigInteger P_PLUS_3_DIV_8 = P.add(BigInteger.valueOf(3)).shiftRight(3);

    // Base point B = (Bx, By)
    private static final BigInteger BY = BigInteger.valueOf(4)
            .multiply(BigInteger.valueOf(5).modInverse(P)).mod(P);
    private static final BigInteger BX = recoverX(BY, 0);
    private static final ExtPoint BASE_POINT = new ExtPoint(BX, BY, BigInteger.ONE, BX.multiply(BY).mod(P));
    private static final ExtPoint IDENTITY = new ExtPoint(BigInteger.ZERO, BigInteger.ONE, BigInteger.ONE, BigInteger.ZERO);

    private Ed25519Verifier() {
    }

    private static final class ExtPoint {
        final BigInteger x, y, z, t;

        ExtPoint(BigInteger x, BigInteger y, BigInteger z, BigInteger t) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.t = t;
        }
    }

    /**
     * Verify a 64-byte Ed25519 signature over exact message bytes with a 32-byte raw public key.
     */
    public static boolean verify(@NonNull byte[] publicKey, @NonNull byte[] message, @NonNull byte[] signature) {
        if (publicKey.length != 32 || signature.length != 64) {
            return false;
        }
        try {
            ExtPoint pointA = decodePoint(publicKey);
            if (pointA == null) {
                return false;
            }
            byte[] rBytes = new byte[32];
            byte[] sBytes = new byte[32];
            System.arraycopy(signature, 0, rBytes, 0, 32);
            System.arraycopy(signature, 32, sBytes, 0, 32);

            ExtPoint pointR = decodePoint(rBytes);
            if (pointR == null) {
                return false;
            }
            BigInteger s = decodeLittleEndian(sBytes);
            // RFC 8032 strict canonical S check: 0 <= S < L
            if (s.signum() < 0 || s.compareTo(L) >= 0) {
                return false;
            }

            MessageDigest sha512 = MessageDigest.getInstance("SHA-512");
            sha512.update(rBytes);
            sha512.update(publicKey);
            sha512.update(message);
            BigInteger k = decodeLittleEndian(sha512.digest()).mod(L);

            // Check [S]B == R + [k]A (co-factored equivalent [8][S]B == [8](R + [k]A))
            ExtPoint sb = scalarMul(BASE_POINT, s);
            ExtPoint ka = scalarMul(pointA, k);
            ExtPoint rhs = pointAdd(pointR, ka);
            return pointsEqual(sb, rhs);
        } catch (NoSuchAlgorithmException | ArithmeticException e) {
            return false;
        }
    }

    private static BigInteger recoverX(BigInteger y, int sign) {
        if (y.compareTo(P) >= 0) {
            return null;
        }
        BigInteger y2 = y.multiply(y).mod(P);
        // x^2 = (y^2 - 1) / (d*y^2 + 1) mod p
        BigInteger num = y2.subtract(BigInteger.ONE).mod(P);
        BigInteger den = D.multiply(y2).add(BigInteger.ONE).mod(P);
        if (den.signum() == 0) {
            return null;
        }
        BigInteger x2 = num.multiply(den.modInverse(P)).mod(P);
        if (x2.signum() == 0) {
            return sign == 1 ? null : BigInteger.ZERO;
        }
        BigInteger x = x2.modPow(P_PLUS_3_DIV_8, P);
        if (!x.multiply(x).subtract(x2).mod(P).equals(BigInteger.ZERO)) {
            x = x.multiply(I_CONST).mod(P);
        }
        if (!x.multiply(x).subtract(x2).mod(P).equals(BigInteger.ZERO)) {
            return null;
        }
        if (x.testBit(0) != (sign == 1)) {
            x = P.subtract(x);
        }
        return x;
    }

    private static ExtPoint decodePoint(byte[] enc) {
        if (enc.length != 32) return null;
        byte[] copy = enc.clone();
        int sign = (copy[31] & 0x80) != 0 ? 1 : 0;
        copy[31] &= 0x7F;
        BigInteger y = decodeLittleEndian(copy);
        if (y.compareTo(P) >= 0) {
            return null;
        }
        BigInteger x = recoverX(y, sign);
        if (x == null) {
            return null;
        }
        return new ExtPoint(x, y, BigInteger.ONE, x.multiply(y).mod(P));
    }

    private static BigInteger decodeLittleEndian(byte[] bytes) {
        byte[] be = new byte[bytes.length];
        for (int i = 0; i < bytes.length; i++) {
            be[bytes.length - 1 - i] = bytes[i];
        }
        return new BigInteger(1, be);
    }

    private static ExtPoint pointAdd(ExtPoint p1, ExtPoint p2) {
        BigInteger a = p1.y.subtract(p1.x).multiply(p2.y.subtract(p2.x)).mod(P);
        BigInteger b = p1.y.add(p1.x).multiply(p2.y.add(p2.x)).mod(P);
        BigInteger c = p1.t.multiply(BigInteger.valueOf(2)).multiply(D).multiply(p2.t).mod(P);
        BigInteger d = p1.z.multiply(BigInteger.valueOf(2)).multiply(p2.z).mod(P);
        BigInteger e = b.subtract(a).mod(P);
        BigInteger f = d.subtract(c).mod(P);
        BigInteger g = d.add(c).mod(P);
        BigInteger h = b.add(a).mod(P);
        return new ExtPoint(
                e.multiply(f).mod(P),
                g.multiply(h).mod(P),
                f.multiply(g).mod(P),
                e.multiply(h).mod(P)
        );
    }

    private static ExtPoint scalarMul(ExtPoint point, BigInteger scalar) {
        ExtPoint q = IDENTITY;
        ExtPoint p = point;
        for (int i = 0; i < scalar.bitLength(); i++) {
            if (scalar.testBit(i)) {
                q = pointAdd(q, p);
            }
            p = pointAdd(p, p);
        }
        return q;
    }

    private static boolean pointsEqual(ExtPoint p1, ExtPoint p2) {
        if (!p1.x.multiply(p2.z).subtract(p2.x.multiply(p1.z)).mod(P).equals(BigInteger.ZERO)) {
            return false;
        }
        return p1.y.multiply(p2.z).subtract(p2.y.multiply(p1.z)).mod(P).equals(BigInteger.ZERO);
    }
}
