package com.devtools.logringbuffer;

public interface FingerprintHashFunction {
    int hash(String fingerprint);

    String version();

    class DefaultFingerprintHashFunction implements FingerprintHashFunction {
        public static final String VERSION = "v1-murmur-style";
        private static final int SEED = 0x9747b28c;

        @Override
        public int hash(String fingerprint) {
            if (fingerprint == null) {
                return 0;
            }
            byte[] data = fingerprint.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            int h1 = SEED;
            int length = data.length;
            int remainder = length & 3;
            int blocks = length >> 2;

            int index = 0;
            for (int i = 0; i < blocks; i++) {
                int k1 = (data[index] & 0xff) |
                        ((data[index + 1] & 0xff) << 8) |
                        ((data[index + 2] & 0xff) << 16) |
                        ((data[index + 3] & 0xff) << 24);
                k1 *= 0xcc9e2d51;
                k1 = Integer.rotateLeft(k1, 15);
                k1 *= 0x1b873593;
                h1 ^= k1;
                h1 = Integer.rotateLeft(h1, 13);
                h1 = h1 * 5 + 0xe6546b64;
                index += 4;
            }

            int k1 = 0;
            switch (remainder) {
                case 3:
                    k1 ^= (data[index + 2] & 0xff) << 16;
                case 2:
                    k1 ^= (data[index + 1] & 0xff) << 8;
                case 1:
                    k1 ^= (data[index] & 0xff);
                    k1 *= 0xcc9e2d51;
                    k1 = Integer.rotateLeft(k1, 15);
                    k1 *= 0x1b873593;
                    h1 ^= k1;
            }

            h1 ^= length;
            h1 ^= h1 >>> 16;
            h1 *= 0x85ebca6b;
            h1 ^= h1 >>> 13;
            h1 *= 0xc2b2ae35;
            h1 ^= h1 >>> 16;
            return h1;
        }

        @Override
        public String version() {
            return VERSION;
        }
    }
}
