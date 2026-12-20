package almacen.modelo;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests unitarios sobre las reglas de cálculo de subtotales, descuentos promocionales,
 * artículos pesables y sumatoria de totales en memoria (sin acceso a base de datos).
 */
class DetalleVentaTest {

    @Test
    @DisplayName("Higiene aplica 8% de descuento recién a partir de 4 unidades")
    void descuentoHigieneDesdeCuatroUnidades() {
        DetalleVenta tresUnidades = new DetalleVenta("779001", "Jabon Tocador", "Higiene", 3, 1000.00);
        assertFalse(tresUnidades.tieneDescuentoAplicado());
        assertEquals(3000.00, tresUnidades.getSubtotal(), 0.001);

        DetalleVenta cuatroUnidades = new DetalleVenta("779001", "Jabon Tocador", "Higiene", 4, 1000.00);
        assertTrue(cuatroUnidades.tieneDescuentoAplicado());
        assertEquals(8.0, cuatroUnidades.getPorcentajeDescuento(), 0.001);
        assertEquals(320.00, cuatroUnidades.getMontoDescuento(), 0.001);
        assertEquals(3680.00, cuatroUnidades.getSubtotal(), 0.001);
    }

    @Test
    @DisplayName("Galletitas aplica 8% de descuento recién a partir de 3 unidades")
    void descuentoGalletitasDesdeTresUnidades() {
        DetalleVenta dosUnidades = new DetalleVenta("779002", "Galletitas Dulces", "Galletitas", 2, 1500.00);
        assertFalse(dosUnidades.tieneDescuentoAplicado());
        assertEquals(3000.00, dosUnidades.getSubtotal(), 0.001);

        DetalleVenta tresUnidades = new DetalleVenta("779002", "Galletitas Dulces", "Galletitas", 3, 1500.00);
        assertTrue(tresUnidades.tieneDescuentoAplicado());
        assertEquals(360.00, tresUnidades.getMontoDescuento(), 0.001);
        assertEquals(4140.00, tresUnidades.getSubtotal(), 0.001);
    }

    @Test
    @DisplayName("Modificar cantidad dinámicamente activa o desactiva el descuento promocional")
    void cambioDeCantidadRecalculaDescuento() {
        DetalleVenta item = new DetalleVenta("779002", "Galletitas Agua", "Galletitas", 2, 1000.00);
        assertFalse(item.tieneDescuentoAplicado());
        assertEquals(2000.00, item.getSubtotal(), 0.001);

        item.setCantidad(3);
        assertTrue(item.tieneDescuentoAplicado());
        assertEquals(2760.00, item.getSubtotal(), 0.001);

        item.setCantidad(1);
        assertFalse(item.tieneDescuentoAplicado());
        assertEquals(1000.00, item.getSubtotal(), 0.001);
    }

    @Test
    @DisplayName("Otras categorías no reciben descuento aunque superen 4 unidades")
    void otrasCategoriasNoAplicanDescuento() {
        DetalleVenta almacen = new DetalleVenta("779003", "Arroz 1Kg", "Almacén", 10, 1200.00);
        assertFalse(almacen.tieneDescuentoAplicado());
        assertEquals(12000.00, almacen.getSubtotal(), 0.001);
    }

    @Test
    @DisplayName("Productos pesables registran fracción exacta en kilos para descuento de stock")
    void detallePesableConservaKilosExactosYSinDescuento() {
        DetalleVenta pesable = DetalleVenta.crearDetallePorMontoPesable(
                "200001", "Asado Especial", 2500.00, 10000.00, 0.2500, 250);

        assertTrue(pesable.esItemPorPeso());
        assertFalse(pesable.tieneDescuentoAplicado());
        assertEquals(2500.00, pesable.getSubtotal(), 0.001);
        assertEquals(0.2500, pesable.getCantidadParaDescuentoStock(), 0.0001);
    }

    @Test
    @DisplayName("Valores negativos en cantidad o precio se normalizan a cero sin producir subtotales negativos")
    void proteccionContraValoresNegativos() {
        DetalleVenta invalido = new DetalleVenta("779999", "Test Negativo", "Almacén", -5, -100.00);
        assertEquals(0, invalido.getCantidad());
        assertEquals(0.0, invalido.getPrecioUnitarioHistorico(), 0.001);
        assertEquals(0.0, invalido.getSubtotal(), 0.001);
    }

    @Test
    @DisplayName("Venta.recalcularTotales suma correctamente ítems unitarios, promocionales y pesables")
    void ventaRecalculaTotalesMixtos() {
        Venta venta = new Venta();
        venta.getDetalles().add(new DetalleVenta("779003", "Yerba 1Kg", "Almacén", 1, 4000.00));
        venta.getDetalles().add(new DetalleVenta("779002", "Galletitas", "Galletitas", 3, 1000.00)); // $2760
        venta.getDetalles().add(DetalleVenta.crearDetallePorMontoPesable(
                "200001", "Queso Cremoso", 1500.00, 6000.00, 0.2500, 250)); // $1500

        venta.recalcularTotales();

        assertEquals(5, venta.getCantidadItems()); // 1 + 3 + 1 renglón pesable
        assertEquals(8260.00, venta.getMontoTotal(), 0.001);
    }
}
