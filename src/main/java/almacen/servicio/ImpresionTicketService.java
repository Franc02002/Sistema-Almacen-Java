package almacen.servicio;

import almacen.modelo.CajaTurno;
import almacen.modelo.ConfiguracionNegocio;
import almacen.modelo.DetalleVenta;
import almacen.modelo.PagoDeuda;
import almacen.modelo.PagoVenta;
import almacen.modelo.ResumenArqueoCaja;
import almacen.modelo.Venta;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.print.PageFormat;
import java.awt.print.Paper;
import java.awt.print.Printable;
import java.awt.print.PrinterException;
import java.awt.print.PrinterJob;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Servicio de formateo e impresión de comprobantes no fiscales para impresoras
 * térmicas de 58 mm y 80 mm (o impresoras virtuales como "Microsoft Print to PDF")
 * usando la API estándar {@link PrinterJob} de Java sin dependencias externas.
 */
public class ImpresionTicketService {

    private static final DateTimeFormatter FMT_FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    public int calcularColumnas(ConfiguracionNegocio cfg) {
        int anchoMm = (cfg != null) ? cfg.getAnchoTicketMm() : 80;
        return anchoMm == 58 ? 32 : 46;
    }

    public String formatearTicketVenta(Venta venta, ConfiguracionNegocio cfg) {
        int cols = calcularColumnas(cfg);
        StringBuilder sb = new StringBuilder();

        agregarEncabezadoComercio(sb, cfg, cols);
        sb.append(lineaSeparadora('=', cols)).append('\n');
        String titulo = venta.estaAnulada()
                ? "TICKET #" + venta.getIdVenta() + " [ANULADO]"
                : "COMPROBANTE DE VENTA #" + venta.getIdVenta();
        sb.append(centrar(titulo, cols)).append('\n');
        sb.append(lineaSeparadora('-', cols)).append('\n');

        if (venta.getFechaHora() != null) {
            sb.append("Fecha : ").append(venta.getFechaHora().toLocalDateTime().format(FMT_FECHA_HORA)).append('\n');
        }
        if (venta.getUsuarioNombre() != null && !venta.getUsuarioNombre().isEmpty()) {
            sb.append("Cajero: ").append(truncar(venta.getUsuarioNombre(), cols - 8)).append('\n');
        }
        if (venta.getNombreCliente() != null && !venta.getNombreCliente().isEmpty()) {
            sb.append("Client: ").append(truncar(venta.getNombreCliente(), cols - 8)).append('\n');
        }
        sb.append(lineaSeparadora('-', cols)).append('\n');

        List<DetalleVenta> detalles = venta.getDetalles();
        for (int i = 0; i < detalles.size(); i++) {
            DetalleVenta d = detalles.get(i);
            sb.append(truncar(d.getNombreProducto(), cols)).append('\n');
            String cantTxt = d.esItemPorPeso()
                    ? String.format("%.3fKg x $%.2f", Double.valueOf(d.getKilosVendidos()),
                            Double.valueOf(d.getPrecioUnitarioHistorico()))
                    : String.format("%d x $%.2f", Integer.valueOf(d.getCantidad()),
                            Double.valueOf(d.getPrecioUnitarioHistorico()));
            String subTxt = String.format("$ %.2f", Double.valueOf(d.getSubtotal()));
            sb.append(alinearIzqDer("  " + cantTxt, subTxt, cols)).append('\n');
            if (d.tieneDescuentoAplicado()) {
                sb.append(alinearIzqDer(
                        String.format("  Dto %.0f%%", Double.valueOf(d.getPorcentajeDescuento())),
                        String.format("-$ %.2f", Double.valueOf(d.getMontoDescuento())),
                        cols)).append('\n');
            }
        }

        sb.append(lineaSeparadora('-', cols)).append('\n');
        sb.append(alinearIzqDer("TOTAL", String.format("$ %.2f", Double.valueOf(venta.getMontoTotal())), cols))
                .append('\n');

        List<PagoVenta> pagos = venta.getPagos();
        if (pagos != null && pagos.size() > 1) {
            sb.append("Pagos (MIXTO):\n");
            for (int i = 0; i < pagos.size(); i++) {
                PagoVenta p = pagos.get(i);
                sb.append(alinearIzqDer("  " + p.getMetodoPago(),
                        String.format("$ %.2f", Double.valueOf(p.getMonto())), cols)).append('\n');
            }
        } else {
            sb.append(alinearIzqDer("Medio de pago", venta.getMetodoPago(), cols)).append('\n');
        }

        if (venta.getMontoRecibidoDecimal().compareTo(BigDecimal.ZERO) > 0) {
            sb.append(alinearIzqDer("Recibido Efec.",
                    String.format("$ %.2f", Double.valueOf(venta.getMontoRecibido())), cols)).append('\n');
            sb.append(alinearIzqDer("Vuelto",
                    String.format("$ %.2f", Double.valueOf(venta.getVuelto())), cols)).append('\n');
        }

        if (venta.getSaldoPendienteDecimal().compareTo(BigDecimal.ZERO) > 0 && !venta.estaAnulada()) {
            sb.append(alinearIzqDer("Saldo Fiado",
                    String.format("$ %.2f", Double.valueOf(venta.getSaldoPendiente())), cols)).append('\n');
        }

        if (venta.getReferenciaExternaMP() != null && !venta.getReferenciaExternaMP().isEmpty()) {
            sb.append("Ref MP: ").append(truncar(venta.getReferenciaExternaMP(), cols - 8)).append('\n');
        }

        if (venta.estaAnulada()) {
            sb.append(lineaSeparadora('-', cols)).append('\n');
            sb.append("TICKET ANULADO\n");
            if (!venta.getMotivoAnulacion().isEmpty()) {
                sb.append("Motivo: ").append(truncar(venta.getMotivoAnulacion(), cols - 8)).append('\n');
            }
        }

        agregarPieComercio(sb, cfg, cols);
        return sb.toString();
    }

    public String formatearReciboFiado(PagoDeuda recibo, String nombreCliente, ConfiguracionNegocio cfg) {
        int cols = calcularColumnas(cfg);
        StringBuilder sb = new StringBuilder();

        agregarEncabezadoComercio(sb, cfg, cols);
        sb.append(lineaSeparadora('=', cols)).append('\n');
        sb.append(centrar("RECIBO CUENTA CORRIENTE #" + recibo.getIdPago(), cols)).append('\n');
        sb.append(lineaSeparadora('-', cols)).append('\n');
        if (recibo.getFechaHora() != null) {
            sb.append("Fecha  : ").append(recibo.getFechaHora().toLocalDateTime().format(FMT_FECHA_HORA)).append('\n');
        }
        sb.append("Cliente: ").append(truncar(nombreCliente, cols - 9)).append('\n');
        sb.append("Medio  : ").append(truncar(recibo.getMetodoPago(), cols - 9)).append('\n');
        sb.append(lineaSeparadora('-', cols)).append('\n');
        sb.append(alinearIzqDer("Saldo anterior", String.format("$ %.2f", Double.valueOf(recibo.getSaldoAnterior())), cols))
                .append('\n');
        sb.append(alinearIzqDer("Monto entregado", String.format("$ %.2f", Double.valueOf(recibo.getMontoEntregado())), cols))
                .append('\n');
        sb.append(alinearIzqDer("Saldo restante", String.format("$ %.2f", Double.valueOf(recibo.getSaldoRestante())), cols))
                .append('\n');
        if (recibo.getObservacion() != null && !recibo.getObservacion().isEmpty()) {
            sb.append(lineaSeparadora('-', cols)).append('\n');
            sb.append("Detalle: ").append(truncar(recibo.getObservacion(), cols - 9)).append('\n');
        }

        agregarPieComercio(sb, cfg, cols);
        return sb.toString();
    }

    public String formatearResumenArqueo(ResumenArqueoCaja arqueo, ConfiguracionNegocio cfg) {
        int cols = calcularColumnas(cfg);
        CajaTurno t = arqueo.getTurno();
        StringBuilder sb = new StringBuilder();

        agregarEncabezadoComercio(sb, cfg, cols);
        sb.append(lineaSeparadora('=', cols)).append('\n');
        sb.append(centrar("ARQUEO DE CAJA - TURNO #" + t.getIdTurno(), cols)).append('\n');
        sb.append(lineaSeparadora('-', cols)).append('\n');
        sb.append("Estado  : ").append(t.getEstado()).append('\n');
        if (t.getFechaApertura() != null) {
            sb.append("Apertura: ").append(t.getFechaApertura().toLocalDateTime().format(FMT_FECHA_HORA)).append('\n');
        }
        sb.append("Cajero  : ").append(truncar(t.getUsuarioApertura(), cols - 10)).append('\n');
        if (t.getFechaCierre() != null) {
            sb.append("Cierre  : ").append(t.getFechaCierre().toLocalDateTime().format(FMT_FECHA_HORA)).append('\n');
        }
        sb.append(lineaSeparadora('-', cols)).append('\n');
        sb.append(alinearIzqDer("Tickets validos", String.valueOf(arqueo.getCantidadVentasValidas()), cols)).append('\n');
        sb.append(alinearIzqDer("Tickets anulados", String.valueOf(arqueo.getCantidadVentasAnuladas()), cols)).append('\n');
        sb.append(alinearIzqDer("Total ventas",
                String.format("$ %.2f", Double.valueOf(arqueo.getTotalVentasValidasDecimal().doubleValue())), cols))
                .append('\n');
        sb.append(lineaSeparadora('-', cols)).append('\n');
        sb.append("VENTAS POR MEDIO:\n");
        for (Map.Entry<String, BigDecimal> entry : arqueo.getVentasPorMedio().entrySet()) {
            sb.append(alinearIzqDer("  " + entry.getKey(),
                    String.format("$ %.2f", Double.valueOf(entry.getValue().doubleValue())), cols)).append('\n');
        }
        if (!arqueo.getCobrosFiadoPorMedio().isEmpty()) {
            sb.append("COBROS DE FIADO:\n");
            for (Map.Entry<String, BigDecimal> entry : arqueo.getCobrosFiadoPorMedio().entrySet()) {
                sb.append(alinearIzqDer("  " + entry.getKey(),
                        String.format("$ %.2f", Double.valueOf(entry.getValue().doubleValue())), cols)).append('\n');
            }
        }
        sb.append(lineaSeparadora('-', cols)).append('\n');
        sb.append(alinearIzqDer("Fondo inicial",
                String.format("$ %.2f", Double.valueOf(t.getMontoInicialEfectivo())), cols)).append('\n');
        sb.append(alinearIzqDer("Ingresos manuales",
                String.format("$ %.2f", Double.valueOf(arqueo.getIngresosManualesDecimal().doubleValue())), cols))
                .append('\n');
        sb.append(alinearIzqDer("Egresos manuales",
                String.format("-$ %.2f", Double.valueOf(arqueo.getEgresosManualesDecimal().doubleValue())), cols))
                .append('\n');
        sb.append(alinearIzqDer("Efectivo esperado",
                String.format("$ %.2f", Double.valueOf(arqueo.getEfectivoEsperadoDecimal().doubleValue())), cols))
                .append('\n');
        sb.append(alinearIzqDer(
                "Transf./QR (" + arqueo.getCantidadPagosTransferenciaQr() + " pago/s)",
                String.format("$ %.2f", Double.valueOf(arqueo.getMontoPagosTransferenciaQrDecimal().doubleValue())), cols))
                .append('\n');
        if (!t.estaAbierta()) {
            sb.append(alinearIzqDer("Efectivo contado",
                    String.format("$ %.2f", Double.valueOf(t.getEfectivoContado())), cols)).append('\n');
            sb.append(alinearIzqDer("Diferencia",
                    String.format("$ %.2f", Double.valueOf(t.getDiferencia())), cols)).append('\n');
        }
        sb.append(lineaSeparadora('=', cols)).append('\n');
        return sb.toString();
    }

    /**
     * Abre el diálogo de impresión del sistema operativo (impresora térmica USB o
     * "Microsoft Print to PDF") configurando el papel acorde a 58 mm u 80 mm.
     */
    public boolean imprimirTexto(String textoComprobante, String nombreTrabajo, ConfiguracionNegocio cfg)
            throws PrinterException {
        PrinterJob job = PrinterJob.getPrinterJob();
        job.setJobName(nombreTrabajo != null ? nombreTrabajo : "Comprobante POS");

        int anchoMm = (cfg != null) ? cfg.getAnchoTicketMm() : 80;
        double anchoPt = (anchoMm / 25.4) * 72.0;
        final String[] lineas = (textoComprobante != null ? textoComprobante : "").split("\\r?\\n");
        final int fontSize = anchoMm == 58 ? 7 : 8;

        PageFormat pf = job.defaultPage();
        Paper paper = new Paper();
        double altoEstimado = Math.max(250.0, (lineas.length + 6) * (fontSize + 3.5));
        paper.setSize(anchoPt, altoEstimado);
        paper.setImageableArea(6, 6, Math.max(40, anchoPt - 12), Math.max(100, altoEstimado - 12));
        pf.setPaper(paper);

        Printable printable = new Printable() {
            @Override
            public int print(Graphics graphics, PageFormat pageFormat, int pageIndex) {
                Graphics2D g2d = (Graphics2D) graphics;
                Font fuente = new Font("Monospaced", Font.PLAIN, fontSize);
                g2d.setFont(fuente);
                FontMetrics fm = g2d.getFontMetrics();
                int lineHeight = fm.getHeight();
                int lineasPorPagina = Math.max(1, (int) (pageFormat.getImageableHeight() / lineHeight));
                int totalPaginas = (int) Math.ceil((double) lineas.length / lineasPorPagina);
                if (pageIndex >= totalPaginas) {
                    return NO_SUCH_PAGE;
                }

                g2d.translate(pageFormat.getImageableX(), pageFormat.getImageableY());
                int inicio = pageIndex * lineasPorPagina;
                int fin = Math.min(lineas.length, inicio + lineasPorPagina);
                int y = fm.getAscent();
                for (int i = inicio; i < fin; i++) {
                    g2d.drawString(lineas[i], 0, y);
                    y += lineHeight;
                }
                return PAGE_EXISTS;
            }
        };

        job.setPrintable(printable, pf);
        if (job.printDialog()) {
            job.print();
            return true;
        }
        return false;
    }

    private void agregarEncabezadoComercio(StringBuilder sb, ConfiguracionNegocio cfg, int cols) {
        String nombre = (cfg != null && !cfg.getNombreNegocio().isEmpty())
                ? cfg.getNombreNegocio().toUpperCase()
                : "SISTEMA POS ALMACEN";
        sb.append(centrar(nombre, cols)).append('\n');
        if (cfg != null && !cfg.getDireccion().isEmpty()) {
            sb.append(centrar(cfg.getDireccion(), cols)).append('\n');
        }
        if (cfg != null && !cfg.getTelefono().isEmpty()) {
            sb.append(centrar("Tel: " + cfg.getTelefono(), cols)).append('\n');
        }
        if (cfg != null && !cfg.getCuit().isEmpty()) {
            sb.append(centrar("CUIT: " + cfg.getCuit(), cols)).append('\n');
        }
    }

    private void agregarPieComercio(StringBuilder sb, ConfiguracionNegocio cfg, int cols) {
        sb.append(lineaSeparadora('=', cols)).append('\n');
        String leyenda = (cfg != null && !cfg.getLeyendaPieTicket().isEmpty())
                ? cfg.getLeyendaPieTicket()
                : "Documento no valido como factura";
        for (String linea : envolverTexto(leyenda, cols)) {
            sb.append(centrar(linea, cols)).append('\n');
        }
    }

    private String lineaSeparadora(char ch, int cols) {
        StringBuilder sb = new StringBuilder(cols);
        for (int i = 0; i < cols; i++) {
            sb.append(ch);
        }
        return sb.toString();
    }

    private String centrar(String texto, int cols) {
        String t = truncar(texto, cols);
        int espacios = Math.max(0, (cols - t.length()) / 2);
        return " ".repeat(espacios) + t;
    }

    private String alinearIzqDer(String izq, String der, int cols) {
        String d = der != null ? der : "";
        int maxIzq = Math.max(1, cols - d.length() - 1);
        String i = truncar(izq != null ? izq : "", maxIzq);
        int espacios = Math.max(1, cols - i.length() - d.length());
        return i + " ".repeat(espacios) + d;
    }

    private String truncar(String texto, int max) {
        if (texto == null) {
            return "";
        }
        String limpio = texto.trim();
        if (limpio.length() <= max) {
            return limpio;
        }
        return limpio.substring(0, Math.max(1, max));
    }

    private List<String> envolverTexto(String texto, int cols) {
        List<String> resultado = new ArrayList<>();
        if (texto == null || texto.trim().isEmpty()) {
            return resultado;
        }
        String[] palabras = texto.trim().split("\\s+");
        StringBuilder linea = new StringBuilder();
        for (String p : palabras) {
            if (linea.length() == 0) {
                linea.append(p);
            } else if (linea.length() + 1 + p.length() <= cols) {
                linea.append(' ').append(p);
            } else {
                resultado.add(linea.toString());
                linea.setLength(0);
                linea.append(p);
            }
        }
        if (linea.length() > 0) {
            resultado.add(linea.toString());
        }
        return resultado;
    }
}
