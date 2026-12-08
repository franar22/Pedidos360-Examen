package com.pedidos360.rabbitadmin.service;

import com.pedidos360.rabbitadmin.config.RabbitAdminProperties;
import com.pedidos360.rabbitadmin.exception.ConflictException;
import com.pedidos360.rabbitadmin.exception.NotFoundException;
import com.pedidos360.rabbitadmin.exception.RabbitOperationException;
import com.pedidos360.rabbitadmin.exception.RabbitUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Cliente HTTP de la Management API de RabbitMQ con FAILOVER entre nodos: si el primer nodo no responde
 * (conexion rechazada o timeout) prueba con el siguiente. Traduce los errores HTTP a excepciones de dominio.
 */
@Component
public class RabbitManagementClient {

    private static final Logger log = LoggerFactory.getLogger(RabbitManagementClient.class);
    private static final Pattern REASON = Pattern.compile("\"reason\"\\s*:\\s*\"(.*?)\"");

    private static final ParameterizedTypeReference<List<Map<String, Object>>> LIST_TYPE = new ParameterizedTypeReference<>() { };
    private static final ParameterizedTypeReference<Map<String, Object>> MAP_TYPE = new ParameterizedTypeReference<>() { };

    private final RestClient restClient;
    private final List<String> baseUrls;

    public RabbitManagementClient(RabbitAdminProperties props) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(props.connectTimeoutMs());
        factory.setReadTimeout(props.readTimeoutMs());
        this.baseUrls = props.managementUrls().stream()
                .map(String::trim)
                .map(u -> u.endsWith("/") ? u.substring(0, u.length() - 1) : u)
                .toList();
        this.restClient = RestClient.builder()
                .requestFactory(factory)
                .defaultHeaders(h -> h.setBasicAuth(props.username(), props.password()))
                .build();
    }

    /** Codifica un segmento de ruta (el vhost "/" se vuelve %2F). */
    public static String enc(String segment) {
        return URLEncoder.encode(segment, StandardCharsets.UTF_8).replace("+", "%20");
    }

    public List<Map<String, Object>> getList(String path) {
        return call(HttpMethod.GET, path, null, LIST_TYPE);
    }

    public Map<String, Object> getMap(String path) {
        return call(HttpMethod.GET, path, null, MAP_TYPE);
    }

    public void put(String path, Object body) {
        call(HttpMethod.PUT, path, body, MAP_TYPE);
    }

    public Map<String, Object> post(String path, Object body) {
        return call(HttpMethod.POST, path, body, MAP_TYPE);
    }

    public List<Map<String, Object>> postForList(String path, Object body) {
        return call(HttpMethod.POST, path, body, LIST_TYPE);
    }

    public void delete(String path) {
        call(HttpMethod.DELETE, path, null, MAP_TYPE);
    }

    private <T> T call(HttpMethod method, String path, Object body, ParameterizedTypeReference<T> type) {
        ResourceAccessException lastNetworkError = null;
        for (String base : baseUrls) {
            try {
                RestClient.RequestBodySpec spec = restClient.method(method)
                        .uri(URI.create(base + path))
                        .accept(MediaType.APPLICATION_JSON);
                if (body != null) {
                    spec = spec.contentType(MediaType.APPLICATION_JSON).body(body);
                }
                return spec.retrieve().body(type);
            } catch (ResourceAccessException ex) {
                lastNetworkError = ex;
                log.warn("Nodo RabbitMQ {} no responde ({}); se prueba el siguiente", base, ex.getMessage());
            } catch (RestClientResponseException ex) {
                throw translate(ex);
            }
        }
        throw new RabbitUnavailableException("Ningun nodo de RabbitMQ responde (" + String.join(", ", baseUrls) + ")",
                lastNetworkError);
    }

    private RuntimeException translate(RestClientResponseException ex) {
        int status = ex.getStatusCode().value();
        String reason = extractReason(ex.getResponseBodyAsString());
        if (status == 404) {
            return new NotFoundException(reason.isEmpty() ? "No existe en RabbitMQ" : reason);
        }
        if (status == 400 || status == 409) {
            return new ConflictException(reason.isEmpty() ? "RabbitMQ rechazo la solicitud" : reason);
        }
        if (status == 401 || status == 403) {
            return new RabbitOperationException("RabbitMQ rechazo las credenciales del servicio (HTTP " + status + ")", ex);
        }
        return new RabbitOperationException("RabbitMQ respondio HTTP " + status + ": " + reason, ex);
    }

    private static String extractReason(String body) {
        if (body == null) {
            return "";
        }
        Matcher m = REASON.matcher(body);
        return m.find() ? m.group(1) : "";
    }
}
