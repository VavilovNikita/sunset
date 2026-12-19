package com.sunsetbeach.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sunsetbeach.error.BadRequestException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.Socket;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** The "photo from a link" rules, with stub DNS and a stub transport - no network. */
class RemoteImageDownloadTests {

    private static final byte[] PNG = {
        (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
        0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01, 0x08, 0x02, 0x00, 0x00, 0x00, (byte) 0x90, 0x77, 0x53,
        (byte) 0xDE, 0x00, 0x00, 0x00, 0x0C, 0x49, 0x44, 0x41, 0x54, 0x08, (byte) 0xD7, 0x63, (byte) 0xF8,
        (byte) 0xCF, (byte) 0xC0, 0x00, 0x00, 0x00, 0x03, 0x00, 0x01, 0x18, (byte) 0xDD, (byte) 0x8D,
        (byte) 0xB0, 0x00, 0x00, 0x00, 0x00, 0x49, 0x45, 0x4E, 0x44, (byte) 0xAE, 0x42, 0x60, (byte) 0x82
    };

    private static InetAddress ip(String text) {
        try {
            return InetAddress.getByAddress(java.net.InetAddress.getByName(text).getAddress());
        } catch (UnknownHostException e) {
            throw new IllegalStateException(e);
        }
    }

    private static RemoteImageGuard guard(String... resolvesTo) {
        return new RemoteImageGuard("images.unsplash.com, images.pexels.com", host -> {
            InetAddress[] all = new InetAddress[resolvesTo.length];
            for (int i = 0; i < all.length; i++) {
                all[i] = ip(resolvesTo[i]);
            }
            return all;
        });
    }

    private static RemoteImageDownloader downloader(RemoteImageGuard guard, RemoteImageTransport transport) {
        return new RemoteImageDownloader(guard, transport, new ImageUploadValidator(), 10_000);
    }

    private static RemoteImageTransport answering(int status, byte[] body, boolean tooLarge) {
        return (target, deadline, max) -> new RemoteImageTransport.Response(status, body, tooLarge);
    }

    @Test
    void anAllowedHttpsImage_isDownloadedAndSniffed() {
        var image = downloader(guard("93.184.216.34"), answering(200, PNG, false)).download("https://images.unsplash.com/photo-1?w=800");
        assertThat(image.extension()).isEqualTo(".png");
    }

    @Test
    void aHostOffTheList_isRefused() {
        assertThatThrownBy(() -> downloader(guard("93.184.216.34"), answering(200, PNG, false)).download("https://evil.example.com/a.png"))
                .isInstanceOf(BadRequestException.class).hasMessage("This site is not allowed for photos");
        // A look-alike that only starts or ends with an allowed name is not that host.
        assertThatThrownBy(() -> downloader(guard("93.184.216.34"), answering(200, PNG, false)).download("https://images.unsplash.com.evil.example/a.png"))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> downloader(guard("93.184.216.34"), answering(200, PNG, false)).download("https://user@images.unsplash.com/a.png"))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void plainHttp_isRefused() {
        assertThatThrownBy(() -> downloader(guard("93.184.216.34"), answering(200, PNG, false)).download("http://images.unsplash.com/a.png"))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("https");
    }

    @Test
    void anAllowedHostThatResolvesToAnInternalAddress_isRefused() {
        for (String internal : new String[] {"127.0.0.1", "10.1.2.3", "172.20.0.5", "192.168.1.9", "169.254.169.254", "100.64.0.1", "::1", "fd00::1"}) {
            assertThatThrownBy(() -> downloader(guard(internal), answering(200, PNG, false)).download("https://images.unsplash.com/a.png"))
                    .as(internal).isInstanceOf(BadRequestException.class).hasMessage("This site is not allowed for photos");
        }
        // One bad answer among good ones is enough (DNS with several records).
        assertThatThrownBy(() -> downloader(guard("93.184.216.34", "10.0.0.1"), answering(200, PNG, false)).download("https://images.unsplash.com/a.png"))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void aRedirectIsAFailure_notFollowed() {
        assertThatThrownBy(() -> downloader(guard("93.184.216.34"), answering(302, null, false)).download("https://images.unsplash.com/a.png"))
                .isInstanceOf(BadRequestException.class).hasMessage("The image could not be downloaded");
    }

    @Test
    void anOversizedBody_isRefused() {
        assertThatThrownBy(() -> downloader(guard("93.184.216.34"), answering(200, null, true)).download("https://images.unsplash.com/a.png"))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("8MB");
    }

    @Test
    void aBodyThatIsNotAnImage_isRefused_withoutEchoingIt() {
        byte[] html = "<html>secret remote body</html>".getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> downloader(guard("93.184.216.34"), answering(200, html, false)).download("https://images.unsplash.com/a.png"))
                .isInstanceOf(BadRequestException.class).hasMessageNotContaining("secret remote body");
    }

    @Test
    void aFailingTransport_saysOnlyOurWords() {
        RemoteImageTransport broken = (t, d, m) -> {
            throw new IOException("internal detail 10.0.0.9");
        };
        assertThatThrownBy(() -> downloader(guard("93.184.216.34"), broken).download("https://images.unsplash.com/a.png"))
                .isInstanceOf(BadRequestException.class).hasMessage("The image could not be downloaded");
    }

    // ---- the real HTTP/1.1 reader, over an in-memory socket ----

    private static HttpsImageTransport transportAnswering(byte[] wire) {
        return new HttpsImageTransport((target, timeout) -> new Socket() {
            @Override public InputStream getInputStream() { return new ByteArrayInputStream(wire); }
            @Override public OutputStream getOutputStream() { return new ByteArrayOutputStream(); }
            @Override public void setSoTimeout(int t) { }
        });
    }

    private static byte[] wire(String head, byte[] body) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(head.getBytes(StandardCharsets.US_ASCII));
        out.writeBytes(body);
        return out.toByteArray();
    }

    private static RemoteImageGuard.Target target() {
        return new RemoteImageGuard.Target("images.unsplash.com", ip("93.184.216.34"), "/a.png");
    }

    @Test
    void transport_readsAPlainBody_andARedirectIsNotFollowed() throws IOException {
        var ok = transportAnswering(wire("HTTP/1.1 200 OK\r\nContent-Length: " + PNG.length + "\r\n\r\n", PNG)).get(target(), 1000, 1000);
        assertThat(ok.body()).isEqualTo(PNG);
        var redirect = transportAnswering(wire("HTTP/1.1 302 Found\r\nLocation: http://127.0.0.1/\r\n\r\n", new byte[0])).get(target(), 1000, 1000);
        assertThat(redirect.status()).isEqualTo(302);
        assertThat(redirect.body()).isNull();
    }

    @Test
    void transport_decodesChunked_andCapsTheBody() throws IOException {
        byte[] chunked = wire("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n",
                ("5\r\nhello\r\n5\r\nworld\r\n0\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        assertThat(transportAnswering(chunked).get(target(), 1000, 100).body()).isEqualTo("helloworld".getBytes(StandardCharsets.US_ASCII));
        assertThat(transportAnswering(chunked).get(target(), 1000, 8).tooLarge()).isTrue();
        // A declared length over the cap is refused before reading anything.
        var declared = transportAnswering(wire("HTTP/1.1 200 OK\r\nContent-Length: 999999999\r\n\r\n", new byte[0])).get(target(), 1000, 1000);
        assertThat(declared.tooLarge()).isTrue();
        // No length at all: read to the end, still capped.
        assertThat(transportAnswering(wire("HTTP/1.1 200 OK\r\n\r\n", new byte[500])).get(target(), 1000, 100).tooLarge()).isTrue();
    }
}
