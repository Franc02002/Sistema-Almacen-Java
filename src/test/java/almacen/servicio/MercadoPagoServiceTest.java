package almacen.servicio;

import almacen.modelo.DetalleVenta;
import almacen.modelo.ResultadoCobroMP;
import almacen.modelo.Venta;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests unitarios de seguridad e invariantes de negocio sobre {@link MercadoPagoService}
 * (ejecutados 100% offline sin realizar peticiones HTTP reales).
 */
class MercadoPagoServiceTest {

    private MercadoPagoService mpService;

    @BeforeEach
    void setUp() {
        mpService = new MercadoPagoService();
    }

    @Test
    @DisplayName("Payload Instore Orders cumple sum(items) == total_amount aún con descuentos de centavos periódicos")
    void payloadCumpleInvariantesConDescuentosPeriodicosYPesables() {
        Venta venta = new Venta();
        // 1 unidad normal: $4000.00
        venta.getDetalles().add(new DetalleVenta("779001", "Yerba \"Especial\" 1Kg", "Almacén", 1, 4000.00));
        // Pesable: $2500.00 (0.250 Kg)
        venta.getDetalles().add(DetalleVenta.crearDetallePorMontoPesable(
                "200001", "Asado Especial", 2500.00, 10000.00, 0.2500, 250));
        // 3 x $100.10 = $300.30 - 8% ($24.02) = $276.28 (276.28 / 3 = 92.09333... centavos periódicos)
        venta.getDetalles().add(new DetalleVenta("779002", "Galletitas Agua", "Galletitas", 3, 100.10));
        venta.recalcularTotales();

        String json = mpService.construirPayloadInstoreOrder(venta, "POS-TEST-001");
        JsonObject orden = JsonParser.parseString(json).getAsJsonObject();

        assertEquals("POS-TEST-001", orden.get("external_reference").getAsString());
        BigDecimal totalOrden = orden.get("total_amount").getAsBigDecimal();
        assertEquals(0, new BigDecimal("6776.28").compareTo(totalOrden));

        JsonArray items = orden.getAsJsonArray("items");
        assertEquals(3, items.size());

        BigDecimal sumaItems = BigDecimal.ZERO;
        for (int i = 0; i < items.size(); i++) {
            JsonObject item = items.get(i).getAsJsonObject();
            BigDecimal unitPrice = item.get("unit_price").getAsBigDecimal();
            int quantity = item.get("quantity").getAsInt();
            BigDecimal totalItem = item.get("total_amount").getAsBigDecimal();

            assertTrue(quantity >= 1, "quantity en MP debe ser entero >= 1");
            assertEquals(0, unitPrice.multiply(BigDecimal.valueOf(quantity)).compareTo(totalItem),
                    "Cada ítem debe cumplir unit_price * quantity == total_amount");
            sumaItems = sumaItems.add(totalItem);
        }

        assertEquals(0, sumaItems.compareTo(totalOrden),
                "La suma de los ítems debe coincidir al centavo con total_amount de la orden");
    }

    @Test
    @DisplayName("Merchant Orders rechaza external_reference ajeno aunque tenga pago approved")
    void merchantOrdersBloqueaReferenciaAjena() {
        String json = """
                {
                  "elements": [
                    {
                      "id": 9001,
                      "external_reference": "POS-OTRA-CAJA-999",
                      "order_status": "paid",
                      "currency_id": "ARS",
                      "paid_amount": 5000.00,
                      "payments": [
                        {"id": 111, "status": "approved", "currency_id": "ARS", "transaction_amount": 5000.00}
                      ]
                    }
                  ]
                }
                """;

        ResultadoCobroMP res = mpService.analizarRespuestaMerchantOrders(json, "POS-MI-CAJA-001", 5000.00);
        assertFalse(res.isAprobado());
        assertEquals(ResultadoCobroMP.ESTADO_PENDIENTE, res.getEstado());
    }

    @Test
    @DisplayName("Merchant Orders no aprueba pagos parciales menores al monto esperado")
    void merchantOrdersNoApruebaPagoParcial() {
        String json = """
                {
                  "elements": [
                    {
                      "id": 9002,
                      "external_reference": "POS-TEST-002",
                      "order_status": "partially_paid",
                      "currency_id": "ARS",
                      "paid_amount": 500.00,
                      "payments": [
                        {"id": 112, "status": "approved", "currency_id": "ARS", "transaction_amount": 500.00}
                      ]
                    }
                  ]
                }
                """;

        ResultadoCobroMP res = mpService.analizarRespuestaMerchantOrders(json, "POS-TEST-002", 5000.00);
        assertFalse(res.isAprobado());
        assertEquals(ResultadoCobroMP.ESTADO_EN_PROCESO, res.getEstado());
    }

    @Test
    @DisplayName("Merchant Orders bloquea pagos en moneda distinta a ARS")
    void merchantOrdersBloqueaMonedaDistintaDeArs() {
        String json = """
                {
                  "elements": [
                    {
                      "id": 9003,
                      "external_reference": "POS-TEST-003",
                      "order_status": "paid",
                      "currency_id": "USD",
                      "paid_amount": 5000.00,
                      "payments": [
                        {"id": 113, "status": "approved", "currency_id": "USD", "transaction_amount": 5000.00}
                      ]
                    }
                  ]
                }
                """;

        ResultadoCobroMP res = mpService.analizarRespuestaMerchantOrders(json, "POS-TEST-003", 5000.00);
        assertFalse(res.isAprobado());
    }

    @Test
    @DisplayName("Merchant Orders aprueba orden válida en ARS cuando la suma de pagos cubre el total")
    void merchantOrdersApruebaPagoCompletoValido() {
        String json = """
                {
                  "elements": [
                    {
                      "id": 9004,
                      "external_reference": "POS-TEST-004",
                      "order_status": "paid",
                      "currency_id": "ARS",
                      "paid_amount": 5000.00,
                      "payments": [
                        {"id": 201, "status": "rejected", "currency_id": "ARS", "transaction_amount": 5000.00},
                        {"id": 202, "status": "approved", "currency_id": "ARS", "transaction_amount": 5000.00}
                      ]
                    }
                  ]
                }
                """;

        ResultadoCobroMP res = mpService.analizarRespuestaMerchantOrders(json, "POS-TEST-004", 5000.00);
        assertTrue(res.isAprobado());
        assertEquals("9004", res.getIdOrdenMP());
        assertEquals("202", res.getIdPagoMP());
        assertEquals(5000.00, res.getMontoPagado(), 0.01);
    }

    @Test
    @DisplayName("Payments Search rechaza pago parcial y aprueba pago completo coincidente")
    void paymentsSearchValidaReferenciaYMonto() {
        String jsonParcial = """
                {
                  "results": [
                    {"id": 301, "external_reference": "POS-PAY-01", "status": "approved", "currency_id": "ARS", "transaction_amount": 100.00}
                  ]
                }
                """;
        ResultadoCobroMP parcial = mpService.analizarRespuestaPayments(jsonParcial, "POS-PAY-01", 2500.00);
        assertFalse(parcial.isAprobado());
        assertEquals(ResultadoCobroMP.ESTADO_EN_PROCESO, parcial.getEstado());

        String jsonCompleto = """
                {
                  "results": [
                    {"id": 302, "external_reference": "POS-PAY-01", "status": "approved", "currency_id": "ARS", "transaction_amount": 2500.00}
                  ]
                }
                """;
        ResultadoCobroMP aprobado = mpService.analizarRespuestaPayments(jsonCompleto, "POS-PAY-01", 2500.00);
        assertTrue(aprobado.isAprobado());
        assertEquals("302", aprobado.getIdPagoMP());
    }
}
