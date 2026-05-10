package com.devtools.tests;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.devtools.digest.HashAlgorithm;
import com.devtools.digest.HashDigestException;
import com.devtools.digest.HashDigestRequest;
import com.devtools.digest.HashDigestResult;
import com.devtools.digest.HashDigestService;
import com.devtools.digest.HashOutputFormat;

class HashDigestAlgorithmAndFormatTest {

    private HashDigestService service;

    @BeforeEach
    void setUp() {
        service = new HashDigestService();
    }

    @Test
    void testMd5EmptyInput() {
        byte[] data = new byte[0];
        String result = service.digestToHexLowercase(data, HashAlgorithm.MD5);
        assertEquals("d41d8cd98f00b204e9800998ecf8427e", result);
    }

    @Test
    void testSha1EmptyInput() {
        byte[] data = new byte[0];
        String result = service.digestToHexLowercase(data, HashAlgorithm.SHA_1);
        assertEquals("da39a3ee5e6b4b0d3255bfef95601890afd80709", result);
    }

    @Test
    void testSha224EmptyInput() {
        byte[] data = new byte[0];
        String result = service.digestToHexLowercase(data, HashAlgorithm.SHA_224);
        assertEquals("d14a028c2a3a2bc9476102bb288234c415a2b01f828ea62ac5b3e42f", result);
    }

    @Test
    void testSha256EmptyInput() {
        byte[] data = new byte[0];
        String result = service.digestToHexLowercase(data, HashAlgorithm.SHA_256);
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", result);
    }

    @Test
    void testSha384EmptyInput() {
        byte[] data = new byte[0];
        String result = service.digestToHexLowercase(data, HashAlgorithm.SHA_384);
        assertEquals("38b060a751ac96384cd9327eb1b1e36a21fdb71114be07434c0cc7bf63f6e1da274edebfe76f65fbd51ad2f14898b95b", result);
    }

    @Test
    void testSha512EmptyInput() {
        byte[] data = new byte[0];
        String result = service.digestToHexLowercase(data, HashAlgorithm.SHA_512);
        assertEquals("cf83e1357eefb8bdf1542850d66d8007d620e4050b5715dc83f4a921d36ce9ce47d0d13c5d85f2b0ff8318d2877eec2f63b931bd47417a81a538327af927da3e", result);
    }

    @Test
    void testMd5HelloWorld() {
        byte[] data = "Hello World".getBytes(StandardCharsets.UTF_8);
        String result = service.digestToHexLowercase(data, HashAlgorithm.MD5);
        assertEquals("b10a8db164e0754105b7a99be72e3fe5", result);
    }

    @Test
    void testSha1HelloWorld() {
        byte[] data = "Hello World".getBytes(StandardCharsets.UTF_8);
        String result = service.digestToHexLowercase(data, HashAlgorithm.SHA_1);
        assertEquals("0a4d55a8d778e5022fab701977c5d840bbc486d0", result);
    }

    @Test
    void testSha224HelloWorld() {
        byte[] data = "Hello World".getBytes(StandardCharsets.UTF_8);
        String result = service.digestToHexLowercase(data, HashAlgorithm.SHA_224);
        assertEquals("c4890faffdb0105d991a461e668e276685401b02eab1ef4372795047", result);
    }

    @Test
    void testSha256HelloWorld() {
        byte[] data = "Hello World".getBytes(StandardCharsets.UTF_8);
        String result = service.digestToHexLowercase(data, HashAlgorithm.SHA_256);
        assertEquals("a591a6d40bf420404a011733cfb7b190d62c65bf0bcda32b57b277d9ad9f146e", result);
    }

    @Test
    void testSha384HelloWorld() {
        byte[] data = "Hello World".getBytes(StandardCharsets.UTF_8);
        String result = service.digestToHexLowercase(data, HashAlgorithm.SHA_384);
        assertEquals("99514329186b2f6ae4a1329e7ee6c610a729636335174ac6b740f9028396fcc803d0e93863a7c3d90f86beee782f4f3f", result);
    }

    @Test
    void testSha512HelloWorld() {
        byte[] data = "Hello World".getBytes(StandardCharsets.UTF_8);
        String result = service.digestToHexLowercase(data, HashAlgorithm.SHA_512);
        assertEquals("2c74fd17edafd80e8447b0d46741ee243b7eb74dd2149a0ab1b9246fb30382f27e853d8585719e0e67cbda0daa8f51671064615d645ae27acb15bfb1447f459b", result);
    }

    @Test
    void testHexUppercaseFormat() {
        byte[] data = "test".getBytes(StandardCharsets.UTF_8);
        String lowercase = service.digestToHexLowercase(data, HashAlgorithm.SHA_256);
        String uppercase = service.digestToHexUppercase(data, HashAlgorithm.SHA_256);
        assertEquals(lowercase.toUpperCase(), uppercase);
    }

    @Test
    void testBase64Format() {
        byte[] data = "Hello World".getBytes(StandardCharsets.UTF_8);
        byte[] digest = service.digestToBytes(data, HashAlgorithm.SHA_256);
        String base64FromBytes = Base64.getEncoder().encodeToString(digest);
        String base64Direct = service.digestToBase64(data, HashAlgorithm.SHA_256);
        assertEquals(base64FromBytes, base64Direct);
    }

    @Test
    void testFormatThroughRequest() {
        byte[] data = "test".getBytes(StandardCharsets.UTF_8);
        HashDigestRequest requestLower = new HashDigestRequest(data, null, null, HashAlgorithm.SHA_256, HashOutputFormat.HEX_LOWERCASE, null);
        HashDigestRequest requestUpper = new HashDigestRequest(data, null, null, HashAlgorithm.SHA_256, HashOutputFormat.HEX_UPPERCASE, null);
        HashDigestRequest requestBase64 = new HashDigestRequest(data, null, null, HashAlgorithm.SHA_256, HashOutputFormat.BASE64, null);

        HashDigestResult resultLower = service.digest(requestLower);
        HashDigestResult resultUpper = service.digest(requestUpper);
        HashDigestResult resultBase64 = service.digest(requestBase64);

        assertEquals(resultLower.hash().toUpperCase(), resultUpper.hash());
        byte[] decoded = Base64.getDecoder().decode(resultBase64.hash());
        assertArrayEquals(resultLower.rawBytes(), decoded);
    }

    @Test
    void testDefaultFormatIsHexLowercase() {
        byte[] data = "test".getBytes(StandardCharsets.UTF_8);
        HashDigestRequest request = new HashDigestRequest(data, null, null, HashAlgorithm.SHA_256, null, null);
        HashDigestResult result = service.digest(request);
        assertEquals(HashOutputFormat.HEX_LOWERCASE, result.format());
        String direct = service.digestToHexLowercase(data, HashAlgorithm.SHA_256);
        assertEquals(direct, result.hash());
    }

    @Test
    void testDigestLengths() {
        byte[] data = "test".getBytes(StandardCharsets.UTF_8);
        assertEquals(16, service.digestToBytes(data, HashAlgorithm.MD5).length);
        assertEquals(20, service.digestToBytes(data, HashAlgorithm.SHA_1).length);
        assertEquals(28, service.digestToBytes(data, HashAlgorithm.SHA_224).length);
        assertEquals(32, service.digestToBytes(data, HashAlgorithm.SHA_256).length);
        assertEquals(48, service.digestToBytes(data, HashAlgorithm.SHA_384).length);
        assertEquals(64, service.digestToBytes(data, HashAlgorithm.SHA_512).length);
    }

    @Test
    void testHexStringLengths() {
        byte[] data = "test".getBytes(StandardCharsets.UTF_8);
        assertEquals(32, service.digestToHexLowercase(data, HashAlgorithm.MD5).length());
        assertEquals(40, service.digestToHexLowercase(data, HashAlgorithm.SHA_1).length());
        assertEquals(56, service.digestToHexLowercase(data, HashAlgorithm.SHA_224).length());
        assertEquals(64, service.digestToHexLowercase(data, HashAlgorithm.SHA_256).length());
        assertEquals(96, service.digestToHexLowercase(data, HashAlgorithm.SHA_384).length());
        assertEquals(128, service.digestToHexLowercase(data, HashAlgorithm.SHA_512).length());
    }

    @Test
    void testAlgorithmJdkNameConsistency() {
        assertEquals("MD5", HashAlgorithm.MD5.getJdkAlgorithmName());
        assertEquals("SHA-1", HashAlgorithm.SHA_1.getJdkAlgorithmName());
        assertEquals("SHA-224", HashAlgorithm.SHA_224.getJdkAlgorithmName());
        assertEquals("SHA-256", HashAlgorithm.SHA_256.getJdkAlgorithmName());
        assertEquals("SHA-384", HashAlgorithm.SHA_384.getJdkAlgorithmName());
        assertEquals("SHA-512", HashAlgorithm.SHA_512.getJdkAlgorithmName());
    }

    @Test
    void testNullDataThrowsException() {
        HashDigestException e = assertThrows(HashDigestException.class, () -> service.digestToBytes(null, HashAlgorithm.SHA_256));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testNullAlgorithmThrowsException() {
        byte[] data = "test".getBytes(StandardCharsets.UTF_8);
        HashDigestException e = assertThrows(HashDigestException.class, () -> service.digestToBytes(data, null));
        assertEquals("INVALID_REQUEST", e.getErrorCode());
    }

    @Test
    void testNullRequestThrowsException() {
        HashDigestException e = assertThrows(HashDigestException.class, () -> service.digest(null));
        assertEquals("NULL_INPUT", e.getErrorCode());
    }

    @Test
    void testRequestWithNullAlgorithmThrowsException() {
        byte[] data = "test".getBytes(StandardCharsets.UTF_8);
        HashDigestRequest request = new HashDigestRequest(data, null, null, null, null, null);
        HashDigestException e = assertThrows(HashDigestException.class, () -> service.digest(request));
        assertEquals("INVALID_REQUEST", e.getErrorCode());
    }

    @Test
    void testEmptyByteArraySameAsEmptyString() {
        byte[] emptyBytes = new byte[0];
        String emptyString = "";
        String bytesHash = service.digestToHexLowercase(emptyBytes, HashAlgorithm.SHA_256);
        String textHash = service.digestTextToHexLowercase(emptyString, HashAlgorithm.SHA_256);
        assertEquals(bytesHash, textHash);
    }

    @Test
    void testBusinessKeyPreserved() {
        byte[] data = "test".getBytes(StandardCharsets.UTF_8);
        String businessKey = "my-key-123";
        HashDigestRequest request = new HashDigestRequest(data, null, null, HashAlgorithm.SHA_256, null, businessKey);
        HashDigestResult result = service.digest(request);
        assertEquals(businessKey, result.businessKey());
    }

    @Test
    void testNullBusinessKey() {
        byte[] data = "test".getBytes(StandardCharsets.UTF_8);
        HashDigestRequest request = new HashDigestRequest(data, null, null, HashAlgorithm.SHA_256, null, null);
        HashDigestResult result = service.digest(request);
        assertNull(result.businessKey());
    }

    @Test
    void testFromBytesFactoryMethod() {
        byte[] data = "test".getBytes(StandardCharsets.UTF_8);
        HashDigestRequest request = HashDigestRequest.fromBytes(data, HashAlgorithm.SHA_256);
        assertArrayEquals(data, request.data());
        assertEquals(HashAlgorithm.SHA_256, request.algorithm());
        assertNull(request.text());
    }

    @Test
    void testFromBytesWithFormat() {
        byte[] data = "test".getBytes(StandardCharsets.UTF_8);
        HashDigestRequest request = HashDigestRequest.fromBytes(data, HashAlgorithm.SHA_256, HashOutputFormat.BASE64);
        assertEquals(HashOutputFormat.BASE64, request.format());
    }

    @Test
    void testFromTextFactoryMethod() {
        String text = "hello";
        HashDigestRequest request = HashDigestRequest.fromText(text, HashAlgorithm.SHA_256);
        assertEquals(text, request.text());
        assertEquals(HashAlgorithm.SHA_256, request.algorithm());
        assertNull(request.data());
    }

    @Test
    void testFromTextWithCharset() {
        String text = "hello";
        HashDigestRequest request = HashDigestRequest.fromText(text, "GBK", HashAlgorithm.SHA_256);
        assertEquals("GBK", request.charset());
    }

    @Test
    void testRawBytesInResult() {
        byte[] data = "test".getBytes(StandardCharsets.UTF_8);
        HashDigestRequest request = HashDigestRequest.fromBytes(data, HashAlgorithm.SHA_256);
        HashDigestResult result = service.digest(request);
        byte[] directBytes = service.digestToBytes(data, HashAlgorithm.SHA_256);
        assertArrayEquals(directBytes, result.rawBytes());
    }

    @Test
    void testSameInputSameResult() {
        byte[] data = "consistent input".getBytes(StandardCharsets.UTF_8);
        String result1 = service.digestToHexLowercase(data, HashAlgorithm.SHA_256);
        String result2 = service.digestToHexLowercase(data, HashAlgorithm.SHA_256);
        String result3 = service.digestToHexLowercase(data, HashAlgorithm.SHA_256);
        assertEquals(result1, result2);
        assertEquals(result2, result3);
    }
}
