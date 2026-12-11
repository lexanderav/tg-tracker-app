package com.example.tracker.service;

import com.example.tracker.config.TelegramProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TelegramInitDataService {

    public record TelegramUser(long id, String username) {
    }

    private final TelegramProperties properties;
    private final ObjectMapper objectMapper;

    public TelegramInitDataService(TelegramProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public TelegramUser resolveUser(String initData) {
        if (initData == null || initData.isBlank()) {
            if (properties.allowMockInitData()) {
                return new TelegramUser(100001L, "demo_user");
            }
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Missing Telegram initData");
        }

        Map<String, String> params = parseQuery(initData);
        String hash = params.remove("hash");
        if (hash == null || hash.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Missing initData hash");
        }

        if (properties.hasBotToken()) {
            String dataCheckString = params.entrySet().stream()
                    .map(e -> e.getKey() + "=" + e.getValue())
                    .collect(Collectors.joining("\n"));
            byte[] secretKey = hmacSha256("WebAppData".getBytes(StandardCharsets.UTF_8),
                    properties.botToken().getBytes(StandardCharsets.UTF_8));
            byte[] expectedHash = hmacSha256(secretKey, dataCheckString.getBytes(StandardCharsets.UTF_8));
            byte[] actualHash = HexFormat.of().parseHex(hash);

            if (!MessageDigest.isEqual(expectedHash, actualHash)) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid Telegram initData signature");
            }
        } else if (!properties.allowMockInitData()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Bot token is not configured");
        }

        String userJson = params.get("user");
        if (userJson == null || userJson.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Missing user in initData");
        }

        try {
            JsonNode node = objectMapper.readTree(userJson);
            long id = node.path("id").asLong(0L);
            if (id <= 0) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid user id");
            }
            return new TelegramUser(id, node.path("username").asText(""));
        } catch (ResponseStatusException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Failed to parse Telegram user", ex);
        }
    }

    private Map<String, String> parseQuery(String raw) {
        Map<String, String> map = new TreeMap<>();
        for (String pair : raw.split("&")) {
            int idx = pair.indexOf('=');
            if (idx > 0) {
                String key = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8);
                String val = URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8);
                map.put(key, val);
            }
        }
        return map;
    }

    private byte[] hmacSha256(byte[] key, byte[] data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(data);
        } catch (Exception ex) {
            throw new IllegalStateException("HMAC calculation failed", ex);
        }
    }
}
