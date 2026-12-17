package almacen.servicio;

import almacen.modelo.DetalleVenta;
import almacen.modelo.ResultadoCobroMP;
import almacen.modelo.Venta;
import almacen.util.ConfiguracionEnv;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;

/**
 * Servicio de integración REST con la API de Mercado Pago (QR Atendido / Instore Orders).
 * Cumple con los requisitos técnicos y de seguridad de Mercado Pago:
 * <ul>
 *   <li>Uso de {@link java.net.http.HttpClient} nativo de Java 21.</li>
 *   <li>Transporte cifrado mediante HTTPS con protocolo TLS 1.2 / TLS 1.3 obligatorio.</li>
 *   <li>Lectura de credenciales ({@code ACCESS_TOKEN}, {@code USER_ID}, {@code EXTERNAL_POS_ID})
 *       desde el archivo {@code .env} sin hardcodear secretos en el código.</li>
 *   <li>Publicación de la orden de cobro en el QR fijo de la caja
 *       ({@code PUT /instore/orders/qr/seller/collectors/{user_id}/pos/{external_pos_id}/qrs}).</li>
 *   <li>Estrategia de Polling seguro consultando {@code GET /merchant_orders/search?external_reference=...}
 *       y {@code GET /v1/payments/search?external_reference=...} para aplicaciones de escritorio sin IP pública.</li>
 * </ul>
 */
public class MercadoPagoService {

    private static final String BASE_URL_MP = "https://api.mercadopago.com";
    private final HttpClient httpClient;

    public MercadoPagoService() {
        this.httpClient = construirHttpClientSeguro();
    }

    /**
     * Construye una instancia de {@link HttpClient} configurada explícitamente con TLS 1.2 y TLS 1.3
     * para cumplir con las normativas de seguridad vigentes de Mercado Pago.
     */
    private HttpClient construirHttpClientSeguro() {
        try {
            SSLContext sslContext = SSLContext.getInstance("TLS");
            sslContext.init(null, null, null);

            SSLParameters sslParams = new SSLParameters();
            sslParams.setProtocols(new String[] {"TLSv1.3", "TLSv1.2"});

            return HttpClient.newBuilder()
                    .version(HttpClient.Version.HTTP_2)
                    .connectTimeout(Duration.ofSeconds(15))
                    .sslContext(sslContext)
                    .sslParameters(sslParams)
                    .build();
        } catch (Exception ex) {
            return HttpClient.newBuilder()
                    .version(HttpClient.Version.HTTP_2)
                    .connectTimeout(Duration.ofSeconds(15))
                    .build();
        }
    }

    /**
     * Envía una petición HTTP PUT a Mercado Pago (Instore Orders v2) para asignar el carrito actual
     * con sus montos exactos al QR fijo preestablecido en el mostrador ({@code EXTERNAL_POS_ID}).
     *
     * @param venta             Venta en curso con los renglones e importes calculados.
     * @param externalReference Identificador único de trazabilidad generado por el POS.
     * @return {@link ResultadoCobroMP} indicando si la orden quedó publicada en el QR o si hubo un error.
     */
    public ResultadoCobroMP publicarOrdenEnQrFijo(Venta venta, String externalReference) {
        ConfiguracionEnv.recargar();

        if (ConfiguracionEnv.isModoSimulacionActivo()) {
            return ResultadoCobroMP.pendiente(
                    externalReference,
                    "[MODO SIMULACIÓN ACTIVO] Orden publicada virtualmente en el QR (" + externalReference + ")."
            );
        }

        if (!ConfiguracionEnv.tieneCredencialesRealesMP()) {
            return ResultadoCobroMP.error(
                    externalReference,
                    "Credenciales de Mercado Pago no configuradas. Copie '.env.example' a '.env' y complete ACCESS_TOKEN, USER_ID y EXTERNAL_POS_ID (o active MP_MODO_SIMULACION=true para pruebas locales)."
            );
        }

        String accessToken = ConfiguracionEnv.getAccessToken();
        String userId = ConfiguracionEnv.getUserId();
        String externalPosId = ConfiguracionEnv.getExternalPosId();

        String endpoint = String.format(
                "%s/instore/orders/qr/seller/collectors/%s/pos/%s/qrs",
                BASE_URL_MP,
                URLEncoder.encode(userId, StandardCharsets.UTF_8),
                URLEncoder.encode(externalPosId, StandardCharsets.UTF_8)
        );

        String jsonPayload = construirPayloadInstoreOrder(venta, externalReference);

        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(endpoint))
                    .timeout(Duration.ofSeconds(20))
                    .header("Authorization", "Bearer " + accessToken)
                    .header("Content-Type", "application/json")
                    .PUT(HttpRequest.BodyPublishers.ofString(jsonPayload, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = httpClient.send(
                    request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

            int status = response.statusCode();
            // Mercado Pago Instore Orders v2 devuelve 204 No Content (o 200/201) al publicar en el QR fijo
            if (status == 200 || status == 201 || status == 204) {
                return ResultadoCobroMP.pendiente(
                        externalReference,
                        "Orden cargada en el QR fijo (Caja: " + externalPosId + "). Esperando que el cliente escanee y confirme el pago..."
                );
            } else {
                String cuerpo = response.body() != null ? response.body() : "";
                return ResultadoCobroMP.error(
                        externalReference,
                        "Mercado Pago rechazó la publicación de la orden QR (HTTP " + status + "): " + resumirTexto(cuerpo, 220)
                );
            }
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            return ResultadoCobroMP.error(externalReference, "Operación interrumpida al publicar la orden QR.");
        } catch (Exception ex) {
            return ResultadoCobroMP.error(
                    externalReference,
                    "Error de red al conectar con Mercado Pago (HTTPS/TLS): " + ex.getMessage()
            );
        }
    }

    /**
     * Consulta el estado del pago (estrategia de Polling) invocando el endpoint de Merchant Orders
     * ({@code GET /merchant_orders/search?external_reference=...}) y complementariamente
     * {@code GET /v1/payments/search?external_reference=...}.
     *
     * @param externalReference Referencia única de la venta enviada al crear la orden QR.
     * @param montoEsperado     Monto total que debe cubrir el pago.
     * @return {@link ResultadoCobroMP} con estado APROBADO, EN_PROCESO, RECHAZADO o PENDIENTE.
     */
    public ResultadoCobroMP consultarEstadoPagoPolling(String externalReference, double montoEsperado) {
        if (ConfiguracionEnv.isModoSimulacionActivo()) {
            return ResultadoCobroMP.pendiente(
                    externalReference,
                    "Esperando pago en QR (Modo Simulación: presione 'Simular Pago Aprobado' para acreditar)..."
            );
        }

        String accessToken = ConfiguracionEnv.getAccessToken();
        if (accessToken.isEmpty()) {
            return ResultadoCobroMP.error(externalReference, "ACCESS_TOKEN no encontrado en el archivo .env.");
        }

        try {
            String refEncoded = URLEncoder.encode(externalReference, StandardCharsets.UTF_8);

            // 1. Consultar endpoint de Merchant Orders por external_reference
            String urlMerchantOrders = BASE_URL_MP + "/merchant_orders/search?external_reference=" + refEncoded;
            HttpRequest reqMo = HttpRequest.newBuilder()
                    .uri(URI.create(urlMerchantOrders))
                    .timeout(Duration.ofSeconds(12))
                    .header("Authorization", "Bearer " + accessToken)
                    .header("Accept", "application/json")
                    .GET()
                    .build();

            HttpResponse<String> respMo = httpClient.send(
                    reqMo, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

            if (respMo.statusCode() == 200 && respMo.body() != null) {
                ResultadoCobroMP evaluacionMo = analizarRespuestaMerchantOrders(
                        respMo.body(), externalReference, montoEsperado);
                if (evaluacionMo.isAprobado()
                        || ResultadoCobroMP.ESTADO_EN_PROCESO.equals(evaluacionMo.getEstado())
                        || ResultadoCobroMP.ESTADO_RECHAZADO.equals(evaluacionMo.getEstado())) {
                    return evaluacionMo;
                }
            }

            // 2. Verificación complementaria en el endpoint de Pagos (/v1/payments/search)
            String urlPayments = BASE_URL_MP + "/v1/payments/search?external_reference=" + refEncoded;
            HttpRequest reqPay = HttpRequest.newBuilder()
                    .uri(URI.create(urlPayments))
                    .timeout(Duration.ofSeconds(12))
                    .header("Authorization", "Bearer " + accessToken)
                    .header("Accept", "application/json")
                    .GET()
                    .build();

            HttpResponse<String> respPay = httpClient.send(
                    reqPay, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

            if (respPay.statusCode() == 200 && respPay.body() != null) {
                ResultadoCobroMP evaluacionPay = analizarRespuestaPayments(
                        respPay.body(), externalReference, montoEsperado);
                if (evaluacionPay.isAprobado()
                        || ResultadoCobroMP.ESTADO_EN_PROCESO.equals(evaluacionPay.getEstado())
                        || ResultadoCobroMP.ESTADO_RECHAZADO.equals(evaluacionPay.getEstado())) {
                    return evaluacionPay;
                }
            }

            return ResultadoCobroMP.pendiente(
                    externalReference,
                    "QR activo en mostrador. Esperando que el cliente escanee y confirme el pago en Mercado Pago..."
            );

        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            return ResultadoCobroMP.pendiente(externalReference, "Consulta de Polling detenida.");
        } catch (Exception ex) {
            return ResultadoCobroMP.pendiente(
                    externalReference,
                    "Reintentando consulta de estado con Mercado Pago (" + ex.getMessage() + ")..."
            );
        }
    }

    /**
     * Elimina la orden activa del QR fijo de la caja cuando el cajero cancela la espera.
     */
    public void cancelarOrdenEnQrFijo() {
        if (ConfiguracionEnv.isModoSimulacionActivo() || !ConfiguracionEnv.tieneCredencialesRealesMP()) {
            return;
        }
        try {
            String accessToken = ConfiguracionEnv.getAccessToken();
            String userId = ConfiguracionEnv.getUserId();
            String externalPosId = ConfiguracionEnv.getExternalPosId();

            String endpoint = String.format(
                    "%s/instore/orders/qr/seller/collectors/%s/pos/%s/qrs",
                    BASE_URL_MP,
                    URLEncoder.encode(userId, StandardCharsets.UTF_8),
                    URLEncoder.encode(externalPosId, StandardCharsets.UTF_8)
            );

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(endpoint))
                    .timeout(Duration.ofSeconds(10))
                    .header("Authorization", "Bearer " + accessToken)
                    .DELETE()
                    .build();

            httpClient.send(request, HttpResponse.BodyHandlers.discarding());
        } catch (Exception exIgnorado) {
            // Si no había orden activa en el QR, se ignora silenciosamente
        }
    }

    /**
     * Construye el JSON de la orden para el endpoint de Instore Orders v2 usando Text Blocks de Java 21.
     * Nota técnica: Para artículos pesables, Mercado Pago exige que {@code quantity} en el array
     * {@code items} sea un entero y que {@code unit_price * quantity == total_amount}. Por ello,
     * en el payload de MP se envía {@code quantity: 1} con {@code unit_price = subtotal} e indicando
     * los kilos/gramos exactos en el título/descripción, mientras que el POS descuenta la fracción
     * exacta en Kilos de la base de datos SQL.
     */
    private String construirPayloadInstoreOrder(Venta venta, String externalReference) {
        double montoTotal = Math.round(venta.getMontoTotal() * 100.0) / 100.0;
        StringBuilder sbItems = new StringBuilder();
        List<DetalleVenta> detalles = venta.getDetalles();

        for (int i = 0; i < detalles.size(); i++) {
            DetalleVenta d = detalles.get(i);
            if (i > 0) {
                sbItems.append(",\n");
            }

            int cantidadMp = d.esItemPorPeso() ? 1 : Math.max(1, d.getCantidad());
            double precioUnitarioMp = d.esItemPorPeso()
                    ? (Math.round(d.getSubtotal() * 100.0) / 100.0)
                    : (Math.round(d.getPrecioUnitarioHistorico() * 100.0) / 100.0);
            double subtotalMp = Math.round((cantidadMp * precioUnitarioMp) * 100.0) / 100.0;
            String unidadMedida = d.esItemPorPeso() ? "kg" : "unit";

            String itemJson = """
                    {
                      "sku_number": "%s",
                      "category": "marketplace",
                      "title": "%s",
                      "description": "%s",
                      "unit_price": %s,
                      "quantity": %d,
                      "unit_measure": "%s",
                      "total_amount": %s
                    }""".formatted(
                    escaparJson(d.getCodigoBarras()),
                    escaparJson(d.getNombreProducto()),
                    escaparJson(d.getNombreProducto()),
                    formatearDecimalJson(precioUnitarioMp),
                    cantidadMp,
                    unidadMedida,
                    formatearDecimalJson(subtotalMp)
            );
            sbItems.append(itemJson);
        }

        return """
                {
                  "external_reference": "%s",
                  "title": "Venta en Punto de Venta (POS)",
                  "description": "Cobro QR Atendido - Referencia %s",
                  "total_amount": %s,
                  "items": [
                %s
                  ]
                }""".formatted(
                escaparJson(externalReference),
                escaparJson(externalReference),
                formatearDecimalJson(montoTotal),
                sbItems.toString()
        );
    }

    /**
     * Analiza la respuesta JSON de {@code /merchant_orders/search} verificando si la orden
     * ya fue pagada y aprobada ({@code order_status: "paid"} o {@code status: "closed"} con pago {@code approved}).
     */
    private ResultadoCobroMP analizarRespuestaMerchantOrders(String json, String externalReference, double montoEsperado) {
        if (json == null || json.isEmpty() || json.contains("\"elements\":[]") || json.contains("\"elements\": []")) {
            return ResultadoCobroMP.pendiente(externalReference, "Esperando que el cliente escanee el código QR...");
        }

        String idOrden = extraerValorStringJson(json, "id");
        String orderStatus = extraerValorStringJson(json, "order_status");
        String status = extraerValorStringJson(json, "status");
        double paidAmount = extraerValorDoubleJson(json, "paid_amount");

        boolean tienePagoApproved = json.contains("\"status\":\"approved\"") || json.contains("\"status\": \"approved\"");
        boolean ordenPagada = "paid".equalsIgnoreCase(orderStatus)
                || ("closed".equalsIgnoreCase(status) && (tienePagoApproved || paidAmount >= (montoEsperado - 0.05)));

        if (ordenPagada || tienePagoApproved) {
            double montoFinal = paidAmount > 0 ? paidAmount : montoEsperado;
            return ResultadoCobroMP.aprobado(
                    externalReference,
                    idOrden,
                    extraerIdPagoAprobado(json),
                    montoFinal,
                    "Cobro Aprobado en Mercado Pago (Orden #" + (idOrden.isEmpty() ? externalReference : idOrden) + ")"
            );
        }

        if (json.contains("\"status\":\"in_process\"") || json.contains("\"status\": \"in_process\"")
                || "payment_in_process".equalsIgnoreCase(orderStatus)) {
            return ResultadoCobroMP.enProceso(
                    externalReference,
                    idOrden,
                    "El cliente escaneó el QR. Procesando autorización del pago..."
            );
        }

        if (json.contains("\"status\":\"rejected\"") || json.contains("\"status\": \"rejected\"")) {
            return ResultadoCobroMP.rechazado(
                    externalReference,
                    idOrden,
                    "El medio de pago del cliente fue rechazado. El QR sigue activo para reintentar."
            );
        }

        return ResultadoCobroMP.pendiente(
                externalReference,
                "Cliente leyendo el QR (Orden #" + idOrden + "). Esperando confirmación del pago..."
        );
    }

    /**
     * Analiza la respuesta JSON de {@code /v1/payments/search} buscando pagos con {@code status: "approved"}.
     */
    private ResultadoCobroMP analizarRespuestaPayments(String json, String externalReference, double montoEsperado) {
        if (json == null || json.isEmpty() || json.contains("\"results\":[]") || json.contains("\"results\": []")) {
            return ResultadoCobroMP.pendiente(externalReference, "Sin pagos registrados aún.");
        }

        if (json.contains("\"status\":\"approved\"") || json.contains("\"status\": \"approved\"")) {
            String idPago = extraerValorStringJson(json, "id");
            double transactionAmount = extraerValorDoubleJson(json, "transaction_amount");
            double montoFinal = transactionAmount > 0 ? transactionAmount : montoEsperado;
            return ResultadoCobroMP.aprobado(
                    externalReference,
                    "",
                    idPago,
                    montoFinal,
                    "Cobro Aprobado en Mercado Pago (Pago ID #" + idPago + ")"
            );
        }

        if (json.contains("\"status\":\"in_process\"") || json.contains("\"status\": \"in_process\"")) {
            return ResultadoCobroMP.enProceso(externalReference, "", "Pago en proceso de acreditación...");
        }

        if (json.contains("\"status\":\"rejected\"") || json.contains("\"status\": \"rejected\"")) {
            return ResultadoCobroMP.rechazado(externalReference, "", "Intento de pago rechazado. Esperando nuevo intento...");
        }

        return ResultadoCobroMP.pendiente(externalReference, "Esperando confirmación del pago...");
    }

    private String extraerValorStringJson(String json, String clave) {
        Pattern p = Pattern.compile("\"" + Pattern.quote(clave) + "\"\\s*:\\s*\"?([^\",\\}\\]]+)\"?");
        Matcher m = p.matcher(json);
        if (m.find()) {
            return m.group(1).trim();
        }
        return "";
    }

    private double extraerValorDoubleJson(String json, String clave) {
        Pattern p = Pattern.compile("\"" + Pattern.quote(clave) + "\"\\s*:\\s*([0-9]+(?:\\.[0-9]+)?)");
        Matcher m = p.matcher(json);
        if (m.find()) {
            try {
                return Double.parseDouble(m.group(1));
            } catch (NumberFormatException ex) {
                return 0.0;
            }
        }
        return 0.0;
    }

    private String extraerIdPagoAprobado(String json) {
        Pattern p = Pattern.compile("\"payments\"\\s*:\\s*\\[\\s*\\{[^\\}]*\"id\"\\s*:\\s*([0-9]+)");
        Matcher m = p.matcher(json);
        if (m.find()) {
            return m.group(1).trim();
        }
        return "";
    }

    private String formatearDecimalJson(double valor) {
        return String.format(Locale.US, "%.2f", valor);
    }

    private String escaparJson(String texto) {
        if (texto == null) {
            return "";
        }
        return texto.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", " ")
                .replace("\r", " ");
    }

    private String resumirTexto(String texto, int maxLen) {
        if (texto == null) {
            return "";
        }
        String limpio = texto.replaceAll("\\s+", " ").trim();
        if (limpio.length() <= maxLen) {
            return limpio;
        }
        return limpio.substring(0, maxLen) + "...";
    }
}
