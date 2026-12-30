package com.nebula.blog.user;

import java.io.IOException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.async.AsyncRequestTimeoutException;

/** The SSE response has already started. A disconnected reader cannot accept an error DTO. */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = InboxStream.class)
public class InboxDisconnectHandler {
    @ExceptionHandler({IOException.class, AsyncRequestTimeoutException.class})
    public void disconnected() {}
}
