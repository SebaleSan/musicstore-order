package com.duoc.order.error;

import java.time.Instant;
import java.util.Map;

public record ErrorResponse(Instant timestamp, int status, String message, String path, Map<String, String> fields) {
}
