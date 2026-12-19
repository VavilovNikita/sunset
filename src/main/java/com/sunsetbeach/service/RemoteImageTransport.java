package com.sunsetbeach.service;

import java.io.IOException;

/** One bounded HTTPS GET to an already checked address. A seam so tests need no network. */
public interface RemoteImageTransport {

    /**
     * @param body the body of the answer; {@code null} when it was not read (a redirect or an error
     *     status) or when it exceeded {@code maxBytes} ({@code tooLarge}).
     */
    record Response(int status, byte[] body, boolean tooLarge) {}

    Response get(RemoteImageGuard.Target target, long deadlineMillis, int maxBytes) throws IOException;
}
