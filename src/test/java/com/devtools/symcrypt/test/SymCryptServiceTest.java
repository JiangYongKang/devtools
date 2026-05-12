package com.devtools.symcrypt.test;

import com.devtools.symcrypt.*;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SymCryptServiceTest {

    private final SymCryptService service = new SymCryptService();

    @Test
    void testAesCbcEncryptDecryptSuccess() {
        String plaintext = "Hello, World!";
        String keyHex = "0123456789abcdef0123456789abcdef";
        String ivHex = "0123456789abcdef0123456789abcdef";

        SymCryptEncryptRequest encryptRequest = SymCryptEncryptRequest.withDefaults(plaintext, keyHex, ivHex);
        SymCryptResult encryptResult = service.encrypt(encryptRequest);

        assertNotNull(encryptResult);
        assertNotNull(encryptResult.output());
        assertEquals(SymCryptAlgorithm.AES, encryptResult.algorithm());
        assertEquals(SymCryptMode.CBC, encryptResult.mode());

        SymCryptDecryptRequest decryptRequest = SymCryptDecryptRequest.withDefaults(
                encryptResult.output(), keyHex, ivHex);
        SymCryptResult decryptResult = service.decrypt(decryptRequest);

        assertEquals(plaintext, decryptResult.output());
    }

    @Test
    void testEncryptOutputDeterministic() {
        String plaintext = "test message";
        String keyHex = "0123456789abcdef0123456789abcdef";
        String ivHex = "0123456789abcdef0123456789abcdef";

        SymCryptEncryptRequest request = SymCryptEncryptRequest.withDefaults(plaintext, keyHex, ivHex);

        SymCryptResult result1 = service.encrypt(request);
        SymCryptResult result2 = service.encrypt(request);

        assertEquals(result1.output(), result2.output());
    }

    @Test
    void testInvalidKeyLengthThrowsException() {
        String plaintext = "test";
        String keyHex = "01234567";
        String ivHex = "0123456789abcdef0123456789abcdef";

        SymCryptEncryptRequest request = SymCryptEncryptRequest.withDefaults(plaintext, keyHex, ivHex);

        SymCryptException ex = assertThrows(SymCryptException.class, () -> service.encrypt(request));
        assertEquals("INVALID_KEY_LENGTH", ex.getErrorCode());
    }

    @Test
    void testInvalidIvLengthThrowsException() {
        String plaintext = "test";
        String keyHex = "0123456789abcdef0123456789abcdef";
        String ivHex = "01234567";

        SymCryptEncryptRequest request = SymCryptEncryptRequest.withDefaults(plaintext, keyHex, ivHex);

        SymCryptException ex = assertThrows(SymCryptException.class, () -> service.encrypt(request));
        assertEquals("INVALID_IV_LENGTH", ex.getErrorCode());
    }

    @Test
    void testDecryptWithWrongKeyFails() {
        String plaintext = "secret message";
        String keyHex = "0123456789abcdef0123456789abcdef";
        String wrongKeyHex = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
        String ivHex = "0123456789abcdef0123456789abcdef";

        SymCryptEncryptRequest encryptRequest = SymCryptEncryptRequest.withDefaults(plaintext, keyHex, ivHex);
        SymCryptResult encryptResult = service.encrypt(encryptRequest);

        SymCryptDecryptRequest decryptRequest = SymCryptDecryptRequest.withDefaults(
                encryptResult.output(), wrongKeyHex, ivHex);

        SymCryptException ex = assertThrows(SymCryptException.class, () -> service.decrypt(decryptRequest));
        assertEquals("DECRYPT_FAILED", ex.getErrorCode());
    }

    @Test
    void testNullInputThrowsException() {
        SymCryptException ex = assertThrows(SymCryptException.class,
                () -> service.encrypt(new SymCryptEncryptRequest(null, null, null, null, null, null, null)));
        assertEquals("NULL_INPUT", ex.getErrorCode());
    }

    @Test
    void testEmptyPlaintextThrowsException() {
        String keyHex = "0123456789abcdef0123456789abcdef";
        String ivHex = "0123456789abcdef0123456789abcdef";

        SymCryptEncryptRequest request = SymCryptEncryptRequest.withDefaults("", keyHex, ivHex);

        SymCryptException ex = assertThrows(SymCryptException.class, () -> service.encrypt(request));
        assertEquals("EMPTY_INPUT", ex.getErrorCode());
    }

    @Test
    void testHexEncoding() {
        String plaintext = "test hex encoding";
        String keyHex = "0123456789abcdef0123456789abcdef";
        String ivHex = "0123456789abcdef0123456789abcdef";

        SymCryptEncryptRequest encryptRequest = new SymCryptEncryptRequest(
                plaintext, keyHex, ivHex,
                SymCryptAlgorithm.AES, SymCryptMode.CBC, SymCryptPadding.PKCS5, SymCryptEncoding.Hex);

        SymCryptResult encryptResult = service.encrypt(encryptRequest);
        assertTrue(encryptResult.output().matches("[0-9a-f]+"));

        SymCryptDecryptRequest decryptRequest = new SymCryptDecryptRequest(
                encryptResult.output(), keyHex, ivHex,
                SymCryptAlgorithm.AES, SymCryptMode.CBC, SymCryptPadding.PKCS5, SymCryptEncoding.Hex);

        SymCryptResult decryptResult = service.decrypt(decryptRequest);
        assertEquals(plaintext, decryptResult.output());
    }

    @Test
    void testInvalidHexCharacters() {
        String plaintext = "test";
        String keyHex = "zzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzz";
        String ivHex = "0123456789abcdef0123456789abcdef";

        SymCryptEncryptRequest request = SymCryptEncryptRequest.withDefaults(plaintext, keyHex, ivHex);

        SymCryptException ex = assertThrows(SymCryptException.class, () -> service.encrypt(request));
        assertEquals("INVALID_HEX", ex.getErrorCode());
    }

    @Test
    void testInputTooLarge() {
        String longText = "a".repeat(2000);

        String keyHex = "0123456789abcdef0123456789abcdef";
        String ivHex = "0123456789abcdef0123456789abcdef";

        SymCryptEncryptRequest request = SymCryptEncryptRequest.withDefaults(longText, keyHex, ivHex);

        SymCryptException ex = assertThrows(SymCryptException.class, () -> service.encrypt(request));
        assertEquals("INPUT_TOO_LARGE", ex.getErrorCode());
    }
}
