package almacen.servicio;

import almacen.modelo.DetalleVenta;
import almacen.modelo.ResultadoCobroMP;
import almacen.modelo.Venta;
import almacen.util.ConfiguracionEnv;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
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
    private final Gson gson;

    public MercadoPagoService() {
        this.httpClient = construirHttpClientSeguro();
        this.gson = new Gson();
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
     * Construye el JSON de la orden para el endpoint de Instore Orders v2 utilizando Gson y BigDecimal.
     * Garantiza dos invariantes obligatorias de la API de Mercado Pago:
     * 1) Para cada ítem: {@code unit_price * quantity == total_amount} (con {@code quantity} entero >= 1),
     *    contemplando tanto artículos pesables como artículos con descuento promocional aplicado.
     * 2) Para la orden global: {@code sum(items.total_amount) == order.total_amount}.
     */
    public String construirPayloadInstoreOrder(Venta venta, String externalReference) {
        JsonArray itemsArray = new JsonArray();
        BigDecimal sumaTotalOrden = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        List<DetalleVenta> detalles = venta.getDetalles();

        for (int i = 0; i < detalles.size(); i++) {
            DetalleVenta d = detalles.get(i);
            BigDecimal subtotalRenglon = BigDecimal.valueOf(d.getSubtotal()).setScale(2, RoundingMode.HALF_UP);
            int cantOriginal = Math.max(1, d.getCantidad());
            String nombreBase = (d.getNombreProducto() != null && !d.getNombreProducto().isEmpty())
                    ? d.getNombreProducto()
                    : "Articulo POS";

            int cantidadMp;
            BigDecimal precioUnitarioMp;
            String tituloMp = nombreBase;
            String unidadMedida = d.esItemPorPeso() ? "kg" : "unit";

            if (d.esItemPorPeso()) {
                cantidadMp = 1;
                precioUnitarioMp = subtotalRenglon;
            } else if (d.tieneDescuentoAplicado()) {
                tituloMp = String.format("%s (%d u. - Dto. %.0f%%)",
                        nombreBase, cantOriginal, d.getPorcentajeDescuento());
                BigDecimal unitarioConDto = subtotalRenglon.divide(
                        BigDecimal.valueOf(cantOriginal), 2, RoundingMode.HALF_UP);
                if (unitarioConDto.multiply(BigDecimal.valueOf(cantOriginal)).compareTo(subtotalRenglon) == 0) {
                    cantidadMp = cantOriginal;
                    precioUnitarioMp = unitarioConDto;
                } else {
                    // Si el descuento genera centavos periódicos no divisibles por la cantidad,
                    // se envía como pack único por el subtotal exacto para evitar rechazo HTTP 400.
                    cantidadMp = 1;
                    precioUnitarioMp = subtotalRenglon;
                }
            } else {
                BigDecimal unitarioHist = BigDecimal.valueOf(d.getPrecioUnitarioHistorico())
                        .setScale(2, RoundingMode.HALF_UP);
                if (unitarioHist.multiply(BigDecimal.valueOf(cantOriginal)).compareTo(subtotalRenglon) == 0) {
                    cantidadMp = cantOriginal;
                    precioUnitarioMp = unitarioHist;
                } else {
                    cantidadMp = 1;
                    precioUnitarioMp = subtotalRenglon;
                }
            }

            BigDecimal totalItemMp = precioUnitarioMp
                    .multiply(BigDecimal.valueOf(cantidadMp))
                    .setScale(2, RoundingMode.HALF_UP);
            sumaTotalOrden = sumaTotalOrden.add(totalItemMp);

            JsonObject itemObj = new JsonObject();
            itemObj.addProperty("sku_number", d.getCodigoBarras() != null ? d.getCodigoBarras() : "");
            itemObj.addProperty("category", "marketplace");
            itemObj.addProperty("title", tituloMp);
            itemObj.addProperty("description", tituloMp);
            itemObj.addProperty("unit_price", precioUnitarioMp);
            itemObj.addProperty("quantity", Integer.valueOf(cantidadMp));
            itemObj.addProperty("unit_measure", unidadMedida);
            itemObj.addProperty("total_amount", totalItemMp);
            itemsArray.add(itemObj);
        }

        JsonObject ordenObj = new JsonObject();
        ordenObj.addProperty("external_reference", externalReference != null ? externalReference : "");
        ordenObj.addProperty("title", "Venta en Punto de Venta (POS)");
        ordenObj.addProperty("description", "Cobro QR Atendido - Referencia " + externalReference);
        ordenObj.addProperty("total_amount", sumaTotalOrden);
        ordenObj.add("items", itemsArray);

        return gson.toJson(ordenObj);
    }

    /**
     * Analiza de forma estructurada con Gson la respuesta JSON de {@code /merchant_orders/search},
     * validando coincidencia exacta de {@code external_reference}, moneda ARS y cobertura total del monto esperado.
     */
    public ResultadoCobroMP analizarRespuestaMerchantOrders(String json, String externalReference, double montoEsperado) {
        if (json == null || json.isBlank()) {
            return ResultadoCobroMP.pendiente(externalReference, "Esperando que el cliente escanee el código QR...");
        }

        try {
            JsonElement raizEl = JsonParser.parseString(json);
            if (!raizEl.isJsonObject()) {
                return ResultadoCobroMP.pendiente(externalReference, "Respuesta inválida al consultar orden QR.");
            }
            JsonObject raiz = raizEl.getAsJsonObject();
            JsonArray elements = obtenerArrayJson(raiz, "elements");
            if (elements == null || elements.isEmpty()) {
                return ResultadoCobroMP.pendiente(externalReference, "Esperando que el cliente escanee el código QR...");
            }

            String ultimoIdOrdenVisto = "";
            boolean hayEnProceso = false;
            boolean hayRechazado = false;
            double montoParcialDetectado = 0.0;

            for (int i = 0; i < elements.size(); i++) {
                JsonElement el = elements.get(i);
                if (!el.isJsonObject()) {
                    continue;
                }
                JsonObject orden = el.getAsJsonObject();
                String extRefOrden = leerStringJson(orden, "external_reference");
                if (!externalReference.equals(extRefOrden)) {
                    continue;
                }

                String idOrden = leerStringJson(orden, "id");
                ultimoIdOrdenVisto = idOrden;
                String orderStatus = leerStringJson(orden, "order_status");
                String monedaOrden = leerStringJson(orden, "currency_id");
                if (!monedaOrden.isEmpty() && !"ARS".equalsIgnoreCase(monedaOrden)) {
                    continue;
                }
                double paidAmountOrden = leerDoubleJson(orden, "paid_amount");

                double sumaPagosAprobados = 0.0;
                int cantPagosAprobados = 0;
                String primerIdPagoAprobado = "";

                JsonArray payments = obtenerArrayJson(orden, "payments");
                if (payments != null) {
                    for (int p = 0; p < payments.size(); p++) {
                        JsonElement pagoEl = payments.get(p);
                        if (!pagoEl.isJsonObject()) {
                            continue;
                        }
                        JsonObject pagoObj = pagoEl.getAsJsonObject();
                        String statusPago = leerStringJson(pagoObj, "status");
                        String monedaPago = leerStringJson(pagoObj, "currency_id");
                        if (!monedaPago.isEmpty() && !"ARS".equalsIgnoreCase(monedaPago)) {
                            continue;
                        }

                        if ("approved".equalsIgnoreCase(statusPago)) {
                            cantPagosAprobados++;
                            if (primerIdPagoAprobado.isEmpty()) {
                                primerIdPagoAprobado = leerStringJson(pagoObj, "id");
                            }
                            double montoPago = leerDoubleJson(pagoObj, "transaction_amount");
                            if (montoPago <= 0.0) {
                                montoPago = leerDoubleJson(pagoObj, "total_paid_amount");
                            }
                            sumaPagosAprobados += montoPago;
                        } else if ("in_process".equalsIgnoreCase(statusPago)
                                || "pending".equalsIgnoreCase(statusPago)
                                || "authorized".equalsIgnoreCase(statusPago)) {
                            hayEnProceso = true;
                        } else if ("rejected".equalsIgnoreCase(statusPago)
                                || "cancelled".equalsIgnoreCase(statusPago)) {
                            hayRechazado = true;
                        }
                    }
                }

                if (cantPagosAprobados > 0) {
                    double montoAcreditado = sumaPagosAprobados > 0.0 ? sumaPagosAprobados : paidAmountOrden;
                    montoAcreditado = Math.round(montoAcreditado * 100.0) / 100.0;
                    if (montoAcreditado + 0.01 >= montoEsperado) {
                        return ResultadoCobroMP.aprobado(
                                externalReference,
                                idOrden,
                                primerIdPagoAprobado,
                                montoAcreditado,
                                "Cobro Aprobado en Mercado Pago (Orden #"
                                        + (idOrden.isEmpty() ? externalReference : idOrden) + ")"
                        );
                    }
                    montoParcialDetectado = Math.max(montoParcialDetectado, montoAcreditado);
                }

                if ("payment_in_process".equalsIgnoreCase(orderStatus)
                        || "partially_paid".equalsIgnoreCase(orderStatus)) {
                    hayEnProceso = true;
                }
            }

            if (montoParcialDetectado > 0.0) {
                return ResultadoCobroMP.enProceso(
                        externalReference,
                        ultimoIdOrdenVisto,
                        String.format("Pago parcial acreditado ($ %.2f de $ %.2f). Esperando saldo restante...",
                                montoParcialDetectado, montoEsperado)
                );
            }

            if (hayEnProceso) {
                return ResultadoCobroMP.enProceso(
                        externalReference,
                        ultimoIdOrdenVisto,
                        "El cliente escaneó el QR. Procesando autorización del pago..."
                );
            }

            if (hayRechazado) {
                return ResultadoCobroMP.rechazado(
                        externalReference,
                        ultimoIdOrdenVisto,
                        "El medio de pago del cliente fue rechazado. El QR sigue activo para reintentar."
                );
            }

            String sufijoOrden = ultimoIdOrdenVisto.isEmpty() ? "" : (" (Orden #" + ultimoIdOrdenVisto + ")");
            return ResultadoCobroMP.pendiente(
                    externalReference,
                    "Esperando confirmación del pago en Mercado Pago" + sufijoOrden + "..."
            );
        } catch (Exception exParse) {
            return ResultadoCobroMP.pendiente(
                    externalReference,
                    "Respuesta temporal incompleta de Mercado Pago. Reintentando..."
            );
        }
    }

    /**
     * Analiza de forma estructurada con Gson la respuesta JSON de {@code /v1/payments/search},
     * exigiendo coincidencia de {@code external_reference}, moneda ARS y monto aprobado suficiente.
     */
    public ResultadoCobroMP analizarRespuestaPayments(String json, String externalReference, double montoEsperado) {
        if (json == null || json.isBlank()) {
            return ResultadoCobroMP.pendiente(externalReference, "Sin pagos registrados aún.");
        }

        try {
            JsonElement raizEl = JsonParser.parseString(json);
            if (!raizEl.isJsonObject()) {
                return ResultadoCobroMP.pendiente(externalReference, "Respuesta inválida al consultar pagos.");
            }
            JsonObject raiz = raizEl.getAsJsonObject();
            JsonArray results = obtenerArrayJson(raiz, "results");
            if (results == null || results.isEmpty()) {
                return ResultadoCobroMP.pendiente(externalReference, "Sin pagos registrados aún.");
            }

            double sumaAprobada = 0.0;
            int cantAprobados = 0;
            String primerIdPago = "";
            boolean hayEnProceso = false;
            boolean hayRechazado = false;

            for (int i = 0; i < results.size(); i++) {
                JsonElement el = results.get(i);
                if (!el.isJsonObject()) {
                    continue;
                }
                JsonObject pago = el.getAsJsonObject();
                String extRefPago = leerStringJson(pago, "external_reference");
                if (!externalReference.equals(extRefPago)) {
                    continue;
                }
                String moneda = leerStringJson(pago, "currency_id");
                if (!moneda.isEmpty() && !"ARS".equalsIgnoreCase(moneda)) {
                    continue;
                }

                String status = leerStringJson(pago, "status");
                if ("approved".equalsIgnoreCase(status)) {
                    cantAprobados++;
                    if (primerIdPago.isEmpty()) {
                        primerIdPago = leerStringJson(pago, "id");
                    }
                    double montoPago = leerDoubleJson(pago, "transaction_amount");
                    sumaAprobada += montoPago;
                } else if ("in_process".equalsIgnoreCase(status)
                        || "pending".equalsIgnoreCase(status)
                        || "authorized".equalsIgnoreCase(status)) {
                    hayEnProceso = true;
                } else if ("rejected".equalsIgnoreCase(status)
                        || "cancelled".equalsIgnoreCase(status)) {
                    hayRechazado = true;
                }
            }

            if (cantAprobados > 0) {
                double montoRedondeado = Math.round(sumaAprobada * 100.0) / 100.0;
                if (montoRedondeado + 0.01 >= montoEsperado) {
                    return ResultadoCobroMP.aprobado(
                            externalReference,
                            "",
                            primerIdPago,
                            montoRedondeado,
                            "Cobro Aprobado en Mercado Pago (Pago ID #" + primerIdPago + ")"
                    );
                }
                return ResultadoCobroMP.enProceso(
                        externalReference,
                        "",
                        String.format("Pago parcial acreditado ($ %.2f de $ %.2f). Esperando saldo restante...",
                                montoRedondeado, montoEsperado)
                );
            }

            if (hayEnProceso) {
                return ResultadoCobroMP.enProceso(externalReference, "", "Pago en proceso de acreditación...");
            }

            if (hayRechazado) {
                return ResultadoCobroMP.rechazado(externalReference, "", "Intento de pago rechazado. Esperando nuevo intento...");
            }

            return ResultadoCobroMP.pendiente(externalReference, "Esperando confirmación del pago...");
        } catch (Exception exParse) {
            return ResultadoCobroMP.pendiente(externalReference, "Reintentando lectura de pagos...");
        }
    }

    private JsonArray obtenerArrayJson(JsonObject obj, String clave) {
        if (obj == null || !obj.has(clave)) {
            return null;
        }
        JsonElement el = obj.get(clave);
        return (el != null && el.isJsonArray()) ? el.getAsJsonArray() : null;
    }

    private String leerStringJson(JsonObject obj, String clave) {
        if (obj == null || !obj.has(clave)) {
            return "";
        }
        JsonElement el = obj.get(clave);
        if (el == null || el.isJsonNull() || !el.isJsonPrimitive()) {
            return "";
        }
        return el.getAsString().trim();
    }

    private double leerDoubleJson(JsonObject obj, String clave) {
        if (obj == null || !obj.has(clave)) {
            return 0.0;
        }
        JsonElement el = obj.get(clave);
        if (el == null || el.isJsonNull() || !el.isJsonPrimitive()) {
            return 0.0;
        }
        try {
            return el.getAsDouble();
        } catch (NumberFormatException | UnsupportedOperationException ex) {
            return 0.0;
        }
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
