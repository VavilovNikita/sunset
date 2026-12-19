package com.sunsetbeach.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import org.springframework.stereotype.Component;

/**
 * HTTP/1.1 over a TLS socket opened to the checked IP. A plain {@code java.net.http} request cannot
 * be sent to an IP while the certificate is verified against the host name, and sending it to the
 * name would let DNS change after the check; so the socket goes to the address, SNI and the
 * certificate check use the name, redirects are never followed (the status is returned), the whole
 * exchange has one deadline and the body is read only up to the cap.
 */
@Component
public class HttpsImageTransport implements RemoteImageTransport {

    /** Test seam: opens the connection (production: TLS to the address). */
    @FunctionalInterface
    interface Opener {
        Socket open(RemoteImageGuard.Target target, int timeoutMillis) throws IOException;
    }

    private static final int MAX_HEADER_BYTES = 16 * 1024;

    private final Opener opener;

    public HttpsImageTransport() {
        this(HttpsImageTransport::openTls);
    }

    HttpsImageTransport(Opener opener) {
        this.opener = opener;
    }

    private static Socket openTls(RemoteImageGuard.Target target, int timeoutMillis) throws IOException {
        Socket raw = new Socket();
        try {
            raw.connect(new InetSocketAddress(target.address(), 443), timeoutMillis);
            raw.setSoTimeout(timeoutMillis);
            SSLSocket tls = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault())
                    .createSocket(raw, target.host(), 443, true);
            SSLParameters params = tls.getSSLParameters();
            params.setServerNames(List.of(new SNIHostName(target.host())));
            params.setEndpointIdentificationAlgorithm("HTTPS");
            tls.setSSLParameters(params);
            tls.startHandshake();
            return tls;
        } catch (IOException | RuntimeException e) {
            raw.close();
            throw e;
        }
    }

    @Override
    public Response get(RemoteImageGuard.Target target, long deadlineMillis, int maxBytes) throws IOException {
        long deadline = System.nanoTime() + deadlineMillis * 1_000_000L;
        try (Socket socket = opener.open(target, (int) Math.min(deadlineMillis, Integer.MAX_VALUE))) {
            String request = "GET " + target.pathAndQuery() + " HTTP/1.1\r\n"
                    + "Host: " + target.host() + "\r\n"
                    + "User-Agent: SunsetBeachMenuPhotos/1.0\r\n"
                    + "Accept: image/*\r\n"
                    + "Accept-Encoding: identity\r\n"
                    + "Connection: close\r\n\r\n";
            socket.getOutputStream().write(request.getBytes(StandardCharsets.US_ASCII));
            socket.getOutputStream().flush();
            InputStream in = new DeadlineStream(socket, deadline);

            String statusLine = readLine(in);
            String[] parts = statusLine.split(" ", 3);
            if (parts.length < 2 || !parts[0].startsWith("HTTP/1.")) {
                throw new IOException("not an HTTP answer");
            }
            int status;
            try {
                status = Integer.parseInt(parts[1]);
            } catch (NumberFormatException e) {
                throw new IOException("not an HTTP answer");
            }
            Map<String, String> headers = new HashMap<>();
            int headerBytes = 0;
            for (String line = readLine(in); !line.isEmpty(); line = readLine(in)) {
                headerBytes += line.length();
                if (headerBytes > MAX_HEADER_BYTES) {
                    throw new IOException("headers too large");
                }
                int colon = line.indexOf(':');
                if (colon > 0) {
                    headers.put(line.substring(0, colon).trim().toLowerCase(Locale.ROOT), line.substring(colon + 1).trim());
                }
            }
            if (status < 200 || status >= 300) {
                return new Response(status, null, false);
            }
            String length = headers.get("content-length");
            if (length != null) {
                try {
                    if (Long.parseLong(length) > maxBytes) {
                        return new Response(status, null, true);
                    }
                } catch (NumberFormatException e) {
                    throw new IOException("bad length");
                }
            }
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            boolean fits = "chunked".equalsIgnoreCase(headers.get("transfer-encoding"))
                    ? readChunked(in, body, maxBytes)
                    : readToEnd(in, body, maxBytes);
            return fits ? new Response(status, body.toByteArray(), false) : new Response(status, null, true);
        }
    }

    private static boolean readToEnd(InputStream in, ByteArrayOutputStream out, int max) throws IOException {
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) != -1) {
            if (out.size() + n > max) {
                return false;
            }
            out.write(buf, 0, n);
        }
        return true;
    }

    private static boolean readChunked(InputStream in, ByteArrayOutputStream out, int max) throws IOException {
        while (true) {
            String sizeLine = readLine(in);
            int semi = sizeLine.indexOf(';');
            long size;
            try {
                size = Long.parseLong((semi >= 0 ? sizeLine.substring(0, semi) : sizeLine).trim(), 16);
            } catch (NumberFormatException e) {
                throw new IOException("bad chunk");
            }
            if (size == 0) {
                return true;
            }
            if (out.size() + size > max) {
                return false;
            }
            byte[] chunk = in.readNBytes((int) size);
            if (chunk.length != size) {
                throw new IOException("short chunk");
            }
            out.write(chunk);
            readLine(in); // the CRLF after the chunk
        }
    }

    private static String readLine(InputStream in) throws IOException {
        StringBuilder line = new StringBuilder();
        int c;
        while ((c = in.read()) != -1) {
            if (c == '\n') {
                int len = line.length();
                if (len > 0 && line.charAt(len - 1) == '\r') {
                    line.setLength(len - 1);
                }
                return line.toString();
            }
            line.append((char) c);
            if (line.length() > MAX_HEADER_BYTES) {
                throw new IOException("line too long");
            }
        }
        throw new IOException("connection closed early");
    }

    /** Every read is bounded by what is left of the one deadline, so a trickling server cannot hold the thread. */
    private static final class DeadlineStream extends InputStream {
        private final Socket socket;
        private final InputStream in;
        private final long deadline;

        DeadlineStream(Socket socket, long deadline) throws IOException {
            this.socket = socket;
            this.in = socket.getInputStream();
            this.deadline = deadline;
        }

        private void arm() throws IOException {
            long left = (deadline - System.nanoTime()) / 1_000_000L;
            if (left <= 0) {
                throw new SocketTimeoutException("deadline");
            }
            socket.setSoTimeout((int) Math.min(left, Integer.MAX_VALUE));
        }

        @Override
        public int read() throws IOException {
            arm();
            return in.read();
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            arm();
            return in.read(b, off, len);
        }
    }
}
