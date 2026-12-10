package io.github.kltyton.kltytonui.resource.async.network;

import io.github.kltyton.kltytonui.resource.Image;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NetworkContentTypeAndSniffTest {

    @Test
    void allowsAzureBlobAndGenericContentTypesForImageAndFontSubresources() {
        String azureUrl = "https://xforgeassets001.xboxlive.com/pf-namespace-b63a0803d3653643/asset.png";
        assertDoesNotThrow(() -> NetworkAsyncHandler.validateContentType(
                "application/x-www-form-urlencoded", azureUrl, NetworkAsyncHandler.ResourceKind.IMAGE));
        assertDoesNotThrow(() -> NetworkAsyncHandler.validateContentType(
                "application/octet-stream", azureUrl, NetworkAsyncHandler.ResourceKind.IMAGE));
        assertDoesNotThrow(() -> NetworkAsyncHandler.validateContentType(
                "binary/octet-stream", azureUrl, NetworkAsyncHandler.ResourceKind.FONT));
        assertDoesNotThrow(() -> NetworkAsyncHandler.validateContentType(
                "image/png", azureUrl, NetworkAsyncHandler.ResourceKind.IMAGE));
        assertDoesNotThrow(() -> NetworkAsyncHandler.validateContentType(
                "text/plain; charset=utf-8", azureUrl, NetworkAsyncHandler.ResourceKind.IMAGE));
        assertDoesNotThrow(() -> NetworkAsyncHandler.validateContentType(
                null, azureUrl, NetworkAsyncHandler.ResourceKind.IMAGE));
    }

    @Test
    void rejectsHtmlAndJsonErrorPagesForAssetSubresourcesButAllowsJsonForFetch() {
        String url = "https://example.invalid/asset";
        assertThrows(IOException.class, () -> NetworkAsyncHandler.validateContentType(
                "text/html; charset=UTF-8", url, NetworkAsyncHandler.ResourceKind.IMAGE));
        assertThrows(IOException.class, () -> NetworkAsyncHandler.validateContentType(
                "application/xhtml+xml", url, NetworkAsyncHandler.ResourceKind.IMAGE));
        assertThrows(IOException.class, () -> NetworkAsyncHandler.validateContentType(
                "application/json", url, NetworkAsyncHandler.ResourceKind.IMAGE));
        assertThrows(IOException.class, () -> NetworkAsyncHandler.validateContentType(
                "application/problem+json; charset=utf-8", url, NetworkAsyncHandler.ResourceKind.FONT));

        assertDoesNotThrow(() -> NetworkAsyncHandler.validateContentType(
                "application/json; charset=utf-8", url, NetworkAsyncHandler.ResourceKind.FETCH));
    }

    @Test
    void sniffsStandardImageMagicHeadersAndFlagsHtmlOrJsonErrorPayloads() {
        byte[] png = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00};
        byte[] jpeg = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0};
        byte[] gif = "GIF89a\u0001\u0000".getBytes(StandardCharsets.US_ASCII);
        byte[] webp = "RIFF\u0010\u0000\u0000\u0000WEBP".getBytes(StandardCharsets.US_ASCII);
        byte[] svg = "  <svg xmlns=\"http://www.w3.org/2000/svg\"></svg>".getBytes(StandardCharsets.UTF_8);

        assertTrue(Image.isPng(png));
        assertTrue(Image.isJpeg(jpeg));
        assertTrue(Image.isGif(gif));
        assertTrue(Image.isWebp(webp));
        assertTrue(Image.looksLikeSvg(svg));
        assertTrue(Image.isSniffedImagePayload(png));
        assertTrue(Image.isSniffedImagePayload(jpeg));
        assertTrue(Image.isSniffedImagePayload(gif));
        assertTrue(Image.isSniffedImagePayload(webp));
        assertTrue(Image.isSniffedImagePayload(svg));

        assertFalse(Image.looksLikeHtmlOrJsonError(png));
        assertFalse(Image.looksLikeHtmlOrJsonError(svg));
        assertTrue(Image.looksLikeHtmlOrJsonError("<!DOCTYPE html><html><body>404</body></html>".getBytes(StandardCharsets.UTF_8)));
        assertTrue(Image.looksLikeHtmlOrJsonError("{\"error\":\"not_found\"}".getBytes(StandardCharsets.UTF_8)));
    }
}
