package almacen.integracion;

import almacen.conexion.ConexionBD;
import almacen.controlador.ControladorAlmacen;
import almacen.dao.MetricaDAO;
import almacen.dao.VentaDAO;
import almacen.modelo.ClienteDeudor;
import almacen.modelo.DetalleVenta;
import almacen.modelo.ModoAjustePrecio;
import almacen.modelo.Producto;
import almacen.modelo.ResumenMetricaDia;
import almacen.modelo.ResumenProductoVenta;
import almacen.modelo.Venta;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Suite de integración para verificar las mejoras operativas del negocio previas a la Oleada 4:
 * 1) Detección de duplicados con distinto precio y ajuste masivo por monto fijo (+$, -$, =$) en productos similares.
 * 2) Consulta de tickets por fecha específica sin pérdida por límite de 20 registros.
 * 3) Rankings de productos más vendidos y menos vendidos acotados al período analizado y semana Lun-Dom.
 * 4) Prevención de clientes duplicados, edición, historial completo y bloqueo de baja con deuda activa en Fiados.
 */
class MejorasNegocioPosTest {

    @TempDir
    Path carpetaTemporal;

    private ControladorAlmacen controlador;
    private VentaDAO ventaDAO;
    private MetricaDAO metricaDAO;

    @BeforeEach
    void setUp() {
        ConexionBD.configurarCarpetaDatos(carpetaTemporal.toString());
        ConexionBD.inicializarBaseDeDatos();
        controlador = new ControladorAlmacen();
        ventaDAO = new VentaDAO();
        metricaDAO = new MetricaDAO();
    }

    @AfterEach
    void tearDown() {
        ConexionBD.cerrarConexion();
    }

    @Test
    @DisplayName("Ajuste masivo por monto fijo (+$, -$, =$) actualiza en lote variedades similares y revierte si quedaría <= $0")
    void ajusteMasivoMontoFijoYDeteccionDuplicados() {
        controlador.guardarProducto("779601", "Manaos Cola 3L", "Gaseosas", 1800.00, 20.0, 4.0, false);
        controlador.guardarProducto("779602", "Manaos Pomelo 3L", "Gaseosas", 1800.00, 15.0, 4.0, false);
        controlador.guardarProducto("779603", "Manaos Lima 3L", "Gaseosas", 1900.00, 12.0, 4.0, false);
        controlador.guardarProducto("779699", "Agua Sin Gas 500ml", "otras Bebidas", 900.00, 30.0, 5.0, false);

        List<String> codigosManaos = Arrays.asList("779601", "779602", "779603");

        // 1) Sumar +$300.00 a todas las Manaos 3L seleccionadas
        String rtaSuma = controlador.actualizarPreciosMontoFijoEnLote(
                codigosManaos, 300.00, ModoAjustePrecio.SUMAR_MONTO);
        assertTrue(rtaSuma.startsWith("OK:"));
        assertEquals(new BigDecimal("2100.00"), controlador.buscarProductoPorCodigo("779601").getPrecioUnitarioDecimal());
        assertEquals(new BigDecimal("2100.00"), controlador.buscarProductoPorCodigo("779602").getPrecioUnitarioDecimal());
        assertEquals(new BigDecimal("2200.00"), controlador.buscarProductoPorCodigo("779603").getPrecioUnitarioDecimal());
        assertEquals(new BigDecimal("900.00"), controlador.buscarProductoPorCodigo("779699").getPrecioUnitarioDecimal());

        // 2) Intentar restar -$2150.00 -> Manaos Cola/Pomelo quedarían en -$50.00, debe hacer Rollback de las 3
        String rtaRechazo = controlador.actualizarPreciosMontoFijoEnLote(
                codigosManaos, 2150.00, ModoAjustePrecio.RESTAR_MONTO);
        assertTrue(rtaRechazo.startsWith("ERROR:"));
        assertEquals(new BigDecimal("2200.00"), controlador.buscarProductoPorCodigo("779603").getPrecioUnitarioDecimal());

        // 3) Fijar precio único =$2350.00 a toda la línea seleccionada
        String rtaFijar = controlador.actualizarPreciosMontoFijoEnLote(
                codigosManaos, 2350.00, ModoAjustePrecio.FIJAR_PRECIO);
        assertTrue(rtaFijar.startsWith("OK:"));
        assertEquals(new BigDecimal("2350.00"), controlador.buscarProductoPorCodigo("779601").getPrecioUnitarioDecimal());
        assertEquals(new BigDecimal("2350.00"), controlador.buscarProductoPorCodigo("779603").getPrecioUnitarioDecimal());

        // 4) Detección de conflicto de nombre exacto con otro código de barras
        Producto conflicto = controlador.buscarConflictoNombreProducto("manaos cola 3l", "779999999");
        assertNotNull(conflicto);
        assertEquals("779601", conflicto.getCodigoBarras());
        assertNull(controlador.buscarConflictoNombreProducto("Manaos Cola 3L", "779601"));
    }

    @Test
    @DisplayName("Consulta de tickets por fecha específica recupera más de 20 ventas del día sin recortar resultados")
    void consultaTicketsPorFechaSinLimiteDeVeinte() {
        controlador.guardarProducto("779701", "Alfajor Triple", "Golosinas", 1000.00, 100.0, 10.0, false);

        LocalDate diaObjetivo = LocalDate.of(2025, 8, 10);
        LocalDate otroDia = LocalDate.of(2025, 8, 11);

        // Registrar 26 tickets en diaObjetivo (superando el antiguo tope fijo de 20)
        for (int i = 1; i <= 26; i++) {
            Venta v = new Venta();
            v.setFechaHora(Timestamp.valueOf(LocalDateTime.of(2025, 8, 10, 9 + (i / 4), i % 60, 0)));
            v.setMetodoPago((i % 2 == 0) ? "EFECTIVO" : "MERCADO PAGO QR");
            v.getDetalles().add(new DetalleVenta("779701", "Alfajor Triple", "Golosinas", 1, 1000.00));
            v.recalcularTotales();
            assertTrue(ventaDAO.registrarVentaTransaccional(v) > 0);
        }

        // Registrar 3 tickets al día siguiente
        for (int i = 1; i <= 3; i++) {
            Venta v = new Venta();
            v.setFechaHora(Timestamp.valueOf(LocalDateTime.of(2025, 8, 11, 10, i, 0)));
            v.setMetodoPago("EFECTIVO");
            v.getDetalles().add(new DetalleVenta("779701", "Alfajor Triple", "Golosinas", 2, 1000.00));
            v.recalcularTotales();
            assertTrue(ventaDAO.registrarVentaTransaccional(v) > 0);
        }

        List<Venta> ticketsDia10 = controlador.obtenerVentasPorFecha(diaObjetivo);
        assertEquals(26, ticketsDia10.size(), "Debe traer los 26 tickets completos del día sin recorte de 20");
        assertEquals(1, ticketsDia10.get(0).getDetalles().size());

        List<Venta> ticketsDia11 = controlador.obtenerVentasPorFecha(otroDia);
        assertEquals(3, ticketsDia11.size());
    }

    @Test
    @DisplayName("Ranking de más vendidos y menos vendidos filtra estrictamente por el período seleccionado")
    void rankingMasYMenosVendidosPorPeriodoYSemanaCalendario() {
        controlador.guardarProducto("801", "Cerveza Rubia 1L", "Cervezas", 3000.00, 40.0, 5.0, false);
        controlador.guardarProducto("802", "Gaseosa Naranja 2L", "Gaseosas", 2000.00, 40.0, 5.0, false);
        controlador.guardarProducto("803", "Vinagre Alcohol", "Almacén", 1200.00, 25.0, 3.0, false);

        // Venta vieja en Mayo (fuera del período de Junio): 10 unidades de Vinagre
        Venta ventaMayo = new Venta();
        ventaMayo.setFechaHora(Timestamp.valueOf(LocalDateTime.of(2025, 5, 10, 14, 0)));
        ventaMayo.setMetodoPago("EFECTIVO");
        ventaMayo.getDetalles().add(new DetalleVenta("803", "Vinagre Alcohol", "Almacén", 10, 1200.00));
        ventaMayo.recalcularTotales();
        ventaDAO.registrarVentaTransaccional(ventaMayo);

        // Ventas en la semana Lun 09/06/2025 al Dom 15/06/2025:
        // Miércoles 11/06: 6 Cervezas ($18000)
        Venta ventaMiercoles = new Venta();
        ventaMiercoles.setFechaHora(Timestamp.valueOf(LocalDateTime.of(2025, 6, 11, 18, 30)));
        ventaMiercoles.setMetodoPago("EFECTIVO");
        ventaMiercoles.getDetalles().add(new DetalleVenta("801", "Cerveza Rubia 1L", "Cervezas", 6, 3000.00));
        ventaMiercoles.recalcularTotales();
        ventaDAO.registrarVentaTransaccional(ventaMiercoles);

        // Sábado 14/06: 2 Gaseosas ($4000)
        Venta ventaSabado = new Venta();
        ventaSabado.setFechaHora(Timestamp.valueOf(LocalDateTime.of(2025, 6, 14, 20, 0)));
        ventaSabado.setMetodoPago("EFECTIVO");
        ventaSabado.getDetalles().add(new DetalleVenta("802", "Gaseosa Naranja 2L", "Gaseosas", 2, 2000.00));
        ventaSabado.recalcularTotales();
        ventaDAO.registrarVentaTransaccional(ventaSabado);

        LocalDate inicioJunio = LocalDate.of(2025, 6, 1);
        LocalDate finJunio = LocalDate.of(2025, 6, 30);

        // En Junio: Más vendido debe ser Cerveza (6 u.), seguido de Gaseosa (2 u.); Vinagre no vendió en Junio
        List<ResumenProductoVenta> topJunio = controlador.obtenerProductosMasVendidosEnPeriodo(inicioJunio, finJunio, 10);
        assertEquals(2, topJunio.size());
        assertEquals("801", topJunio.get(0).getCodigoBarras());
        assertEquals(6, topJunio.get(0).getUnidadesVendidas());

        // En Junio: Menos vendido debe encabezarlo Vinagre con 0 ventas en ese período
        List<ResumenProductoVenta> menosJunio = controlador.obtenerProductosMenosVendidosEnPeriodo(inicioJunio, finJunio, 10);
        assertEquals(3, menosJunio.size());
        assertEquals("803", menosJunio.get(0).getCodigoBarras());
        assertEquals(0, menosJunio.get(0).getUnidadesVendidas());

        // Semana calendario Lun 09/06 al Dom 15/06 consultada desde el Jueves 12/06 debe sumar $22000
        assertEquals(22000.00, metricaDAO.obtenerMontoTotalSemanal(LocalDate.of(2025, 6, 12)), 0.01);

        List<ResumenMetricaDia> desglose = controlador.obtenerDesgloseDeSemana(LocalDate.of(2025, 6, 9));
        ResumenMetricaDia mejorDia = controlador.determinarDiaMasVendido(desglose);
        assertNotNull(mejorDia);
        assertEquals("Miércoles", mejorDia.getNombreDia());
        assertEquals(18000.00, mejorDia.getMontoTotal(), 0.01);
    }

    @Test
    @DisplayName("Fiados previene clientes duplicados, permite editar datos y bloquea la baja mientras exista saldo pendiente")
    void gestionSeguraDeClientesFiado() {
        controlador.guardarProducto("901", "Pan Flauta", "Panes", 2500.00, 10.0, 2.0, true);

        assertTrue(controlador.registrarNuevoClienteDeudor(
                "Maria Gomez", "28999111", "2984556677", "Belgrano 450").startsWith("OK:"));

        // Rechazar duplicado por DNI y por nombre exacto
        assertTrue(controlador.registrarNuevoClienteDeudor(
                "Maria G.", "28999111", "111", "Otra").startsWith("ERROR:"));
        assertTrue(controlador.registrarNuevoClienteDeudor(
                "maria gomez", "99999999", "111", "Otra").startsWith("ERROR:"));

        ClienteDeudor maria = controlador.obtenerClientesConDeuda().get(0);
        int idMaria = maria.getIdCliente();

        // Editar teléfono y dirección
        assertTrue(controlador.actualizarClienteDeudor(
                idMaria, "Maria Gomez", "28999111", "2984000999", "Rivadavia 900").startsWith("OK:"));
        assertEquals("2984000999", controlador.buscarClientePorId(idMaria).getTelefono());

        // Registrar compra al FIADO por $1500
        controlador.iniciarNuevaVenta();
        controlador.agregarProductoPesablePorMonto("901", 1500.00);
        assertNotNull(controlador.confirmarYFinalizarVenta("FIADO", Integer.valueOf(idMaria)));

        // Intentar dar de baja con deuda activa -> debe bloquearse
        String bajaBloqueada = controlador.darDeBajaClienteDeudor(idMaria);
        assertTrue(bajaBloqueada.startsWith("ERROR:"));

        // Saldar deuda total -> ahora sí permite dar de baja conservando el historial de compras
        assertNotNull(controlador.registrarPagoDeudaCliente(idMaria, 1500.00, "EFECTIVO", "Saldado"));
        assertEquals(1, controlador.obtenerHistorialCompletoVentasDeCliente(idMaria).size());

        String bajaExitosa = controlador.darDeBajaClienteDeudor(idMaria);
        assertTrue(bajaExitosa.startsWith("OK:"));
        assertTrue(controlador.obtenerClientesConDeuda().isEmpty());
    }
}
