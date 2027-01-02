package almacen.vista;

import almacen.controlador.ControladorAlmacen;
import almacen.modelo.CajaTurno;
import almacen.modelo.MovimientoCaja;
import almacen.modelo.ResumenArqueoCaja;
import almacen.util.MonedaUtil;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.print.PrinterException;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableModel;

/**
 * Panel de Gestión de Caja: apertura de turno, ingresos y egresos manuales,
 * arqueo en tiempo real por medio de pago, cierre con cálculo de diferencia,
 * impresión de comprobante e historial de turnos cerrados.
 */
public class VentanaCajaArqueo extends JPanel {

    private static final DateTimeFormatter FMT_FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final ControladorAlmacen controlador;
    private final VentanaMenuPrincipal navegador;

    private JLabel lblEstadoTurno;
    private JButton btnAbrirCaja;
    private JButton btnCerrarCaja;
    private JButton btnImprimirArqueo;
    private JTextArea txtResumenArqueo;

    private JComboBox<String> cmbTipoMov;
    private JTextField txtMontoMov;
    private JTextField txtConceptoMov;
    private JButton btnRegistrarMov;
    private DefaultTableModel modeloMovimientos;

    private DefaultTableModel modeloHistorial;
    private JTable tablaHistorial;
    private final List<CajaTurno> historialCargado = new ArrayList<>();

    public VentanaCajaArqueo(ControladorAlmacen controlador, VentanaMenuPrincipal navegador) {
        this.controlador = controlador;
        this.navegador = navegador;
        inicializarUI();
    }

    public void alMostrarPanel() {
        refrescarVista();
    }

    private void inicializarUI() {
        setLayout(new BorderLayout(10, 10));
        setBackground(EstiloUI.COLOR_FONDO_VENTANA);

        JButton btnRefrescar = new JButton("Actualizar Arqueo");
        btnRefrescar.setFont(EstiloUI.FUENTE_ETIQUETA);
        btnRefrescar.addActionListener(e -> refrescarVista());

        JPanel banner = EstiloUI.crearBarraEncabezadoSeccion(
                "CAJA, TURNOS Y ARQUEO",
                e -> {
                    if (navegador != null) {
                        navegador.volverAtras();
                    }
                },
                btnRefrescar);
        add(banner, BorderLayout.NORTH);

        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(EstiloUI.FUENTE_SUBTITULO);
        tabs.setBorder(BorderFactory.createEmptyBorder(4, 12, 12, 12));
        tabs.addTab("1. Turno Activo y Arqueo en Vivo", construirTabTurnoActivo());
        tabs.addTab("2. Historial de Cierres de Caja", construirTabHistorial());
        add(tabs, BorderLayout.CENTER);
    }

    private JPanel construirTabTurnoActivo() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBackground(Color.WHITE);
        panel.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));

        // Encabezado de estado y acciones de turno
        JPanel panelEstado = new JPanel(new BorderLayout(10, 6));
        panelEstado.setBackground(new Color(240, 246, 252));
        panelEstado.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(EstiloUI.COLOR_BOTON_PRIMARIO, 2),
                BorderFactory.createEmptyBorder(10, 14, 10, 14)));

        lblEstadoTurno = new JLabel("ESTADO: CAJA CERRADA");
        lblEstadoTurno.setFont(new Font("SansSerif", Font.BOLD, 18));

        JPanel panelBotonesTurno = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        panelBotonesTurno.setOpaque(false);

        btnAbrirCaja = new JButton("ABRIR CAJA");
        btnAbrirCaja.setFont(EstiloUI.FUENTE_ETIQUETA);
        btnAbrirCaja.setBackground(EstiloUI.COLOR_BOTON_EXITO);
        btnAbrirCaja.setForeground(Color.WHITE);
        btnAbrirCaja.addActionListener(e -> dialogoAbrirCaja());

        btnImprimirArqueo = new JButton("Imprimir Arqueo / PDF");
        btnImprimirArqueo.setFont(EstiloUI.FUENTE_ETIQUETA);
        btnImprimirArqueo.setBackground(EstiloUI.COLOR_BOTON_PRIMARIO);
        btnImprimirArqueo.setForeground(Color.WHITE);
        btnImprimirArqueo.addActionListener(e -> imprimirArqueoActual());

        btnCerrarCaja = new JButton("CERRAR CAJA");
        btnCerrarCaja.setFont(EstiloUI.FUENTE_ETIQUETA);
        btnCerrarCaja.setBackground(EstiloUI.COLOR_BOTON_PELIGRO);
        btnCerrarCaja.setForeground(Color.WHITE);
        btnCerrarCaja.addActionListener(e -> dialogoCerrarCaja());

        panelBotonesTurno.add(btnAbrirCaja);
        panelBotonesTurno.add(btnImprimirArqueo);
        panelBotonesTurno.add(btnCerrarCaja);

        panelEstado.add(lblEstadoTurno, BorderLayout.CENTER);
        panelEstado.add(panelBotonesTurno, BorderLayout.EAST);
        panel.add(panelEstado, BorderLayout.NORTH);

        // Centro dividido: izquierda resumen de arqueo, derecha movimientos manuales
        JPanel panelCentro = new JPanel(new GridLayout(1, 2, 12, 0));
        panelCentro.setOpaque(false);

        txtResumenArqueo = EstiloUI.crearAreaTextoPunteado();
        txtResumenArqueo.setEditable(false);
        txtResumenArqueo.setFont(new Font("Monospaced", Font.BOLD, 13));
        txtResumenArqueo.setBackground(EstiloUI.colorSuperficieSuave());
        JScrollPane scrollResumen = new JScrollPane(txtResumenArqueo);
        scrollResumen.setBorder(BorderFactory.createTitledBorder(" Arqueo en Vivo por Medio de Pago "));
        panelCentro.add(scrollResumen);

        JPanel panelMovs = new JPanel(new BorderLayout(8, 8));
        panelMovs.setOpaque(false);
        panelMovs.setBorder(BorderFactory.createTitledBorder(" Movimientos Manuales de Efectivo (Ingresos / Retiros) "));

        JPanel panelFormMov = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        panelFormMov.setOpaque(false);
        cmbTipoMov = new JComboBox<>(new String[] { MovimientoCaja.TIPO_EGRESO, MovimientoCaja.TIPO_INGRESO });
        cmbTipoMov.setFont(EstiloUI.FUENTE_ETIQUETA);
        txtMontoMov = new JTextField(8);
        txtMontoMov.setFont(EstiloUI.FUENTE_CAMPO);
        txtConceptoMov = new JTextField(16);
        txtConceptoMov.setFont(EstiloUI.FUENTE_CAMPO);
        btnRegistrarMov = new JButton("Registrar");
        btnRegistrarMov.setFont(EstiloUI.FUENTE_ETIQUETA);
        btnRegistrarMov.setBackground(EstiloUI.COLOR_BOTON_ADVERTENCIA);
        btnRegistrarMov.setForeground(Color.WHITE);
        btnRegistrarMov.addActionListener(e -> registrarMovimiento());

        panelFormMov.add(cmbTipoMov);
        panelFormMov.add(new JLabel("$"));
        panelFormMov.add(txtMontoMov);
        panelFormMov.add(new JLabel("Concepto:"));
        panelFormMov.add(txtConceptoMov);
        panelFormMov.add(btnRegistrarMov);
        panelMovs.add(panelFormMov, BorderLayout.NORTH);

        modeloMovimientos = new DefaultTableModel(new String[] { "Hora", "Tipo", "Monto ($)", "Concepto", "Usuario" }, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        JTable tablaMovs = EstiloUI.crearTabla(modeloMovimientos);
        EstiloUI.configurarTabla(tablaMovs);
        panelMovs.add(new JScrollPane(tablaMovs), BorderLayout.CENTER);

        panelCentro.add(panelMovs);
        panel.add(panelCentro, BorderLayout.CENTER);

        return panel;
    }

    private JPanel construirTabHistorial() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBackground(Color.WHITE);
        panel.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));

        String[] cols = new String[] {
            "Turno #", "Estado", "Apertura", "Cierre", "Cajero",
            "Inicial Efec. ($)", "Esperado Efec. ($)", "Contado Efec. ($)", "Dif. Efec. ($)",
            "Transf. / QR (Cant.)", "Transf. / QR ($)"
        };
        modeloHistorial = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        tablaHistorial = EstiloUI.crearTabla(modeloHistorial);
        EstiloUI.configurarTabla(tablaHistorial);
        tablaHistorial.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        panel.add(new JScrollPane(tablaHistorial), BorderLayout.CENTER);

        JPanel pie = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        pie.setOpaque(false);
        JButton btnVerImprimirHist = new JButton("Ver / Imprimir Turno Seleccionado");
        btnVerImprimirHist.setFont(EstiloUI.FUENTE_ETIQUETA);
        btnVerImprimirHist.setBackground(EstiloUI.COLOR_BOTON_PRIMARIO);
        btnVerImprimirHist.setForeground(Color.WHITE);
        btnVerImprimirHist.addActionListener(e -> verEImprimirTurnoHistorial());
        pie.add(btnVerImprimirHist);
        panel.add(pie, BorderLayout.SOUTH);

        return panel;
    }

    private void refrescarVista() {
        CajaTurno abierto = controlador.obtenerTurnoCajaAbierto();
        boolean hayAbierto = (abierto != null);

        btnAbrirCaja.setEnabled(!hayAbierto);
        btnCerrarCaja.setEnabled(hayAbierto);
        btnImprimirArqueo.setEnabled(hayAbierto);
        btnRegistrarMov.setEnabled(hayAbierto);
        txtMontoMov.setEnabled(hayAbierto);
        txtConceptoMov.setEnabled(hayAbierto);

        modeloMovimientos.setRowCount(0);
        if (hayAbierto) {
            String fAp = abierto.getFechaApertura() != null
                    ? abierto.getFechaApertura().toLocalDateTime().format(FMT_FECHA_HORA)
                    : "";
            lblEstadoTurno.setText("CAJA ABIERTA — Turno #" + abierto.getIdTurno()
                    + " | Apertura: " + fAp + " (" + abierto.getUsuarioApertura() + ")");
            lblEstadoTurno.setForeground(EstiloUI.colorTextoExito());

            ResumenArqueoCaja arqueo = controlador.calcularArqueoTurno(abierto.getIdTurno());
            txtResumenArqueo.setText(arqueo != null ? controlador.formatearResumenArqueo(arqueo) : "");
            txtResumenArqueo.setCaretPosition(0);

            for (MovimientoCaja m : controlador.obtenerMovimientosTurnoCaja(abierto.getIdTurno())) {
                String fh = m.getFechaHora() != null ? m.getFechaHora().toLocalDateTime().format(FMT_FECHA_HORA) : "";
                modeloMovimientos.addRow(new Object[] {
                    fh,
                    m.getTipo(),
                    String.format("$ %.2f", Double.valueOf(m.getMonto())),
                    m.getConcepto(),
                    m.getUsuario()
                });
            }
        } else {
            lblEstadoTurno.setText("ESTADO: CAJA CERRADA (Presione 'ABRIR CAJA' para iniciar un turno)");
            lblEstadoTurno.setForeground(EstiloUI.colorTextoPeligro());
            txtResumenArqueo.setText("No hay un turno de caja abierto en este momento.\n\n"
                    + "Abra un turno indicando el fondo inicial de efectivo en el cajón para llevar el control "
                    + "automático de ventas por medio de pago, cobros de fiados, retiros y arqueo final.");
        }

        // Historial
        historialCargado.clear();
        historialCargado.addAll(controlador.obtenerHistorialTurnosCaja(50));
        modeloHistorial.setRowCount(0);
        for (CajaTurno t : historialCargado) {
            String fAp = t.getFechaApertura() != null ? t.getFechaApertura().toLocalDateTime().format(FMT_FECHA_HORA) : "";
            String fCi = t.getFechaCierre() != null ? t.getFechaCierre().toLocalDateTime().format(FMT_FECHA_HORA) : "-";
            BigDecimal esperadoMostrar = t.estaAbierta()
                    ? (controlador.calcularArqueoTurno(t.getIdTurno()) != null
                            ? controlador.calcularArqueoTurno(t.getIdTurno()).getEfectivoEsperadoDecimal()
                            : t.getEfectivoEsperadoDecimal())
                    : t.getEfectivoEsperadoDecimal();
            modeloHistorial.addRow(new Object[] {
                "#" + t.getIdTurno(),
                t.getEstado(),
                fAp,
                fCi,
                t.getUsuarioApertura(),
                String.format("$ %.2f", Double.valueOf(t.getMontoInicialEfectivo())),
                String.format("$ %.2f", Double.valueOf(esperadoMostrar.doubleValue())),
                t.estaAbierta() ? "-" : String.format("$ %.2f", Double.valueOf(t.getEfectivoContado())),
                t.estaAbierta() ? "-" : String.format("$ %.2f", Double.valueOf(t.getDiferencia())),
                Integer.valueOf(t.getCantidadPagosTransferenciaQr()),
                String.format("$ %.2f", Double.valueOf(t.getMontoPagosTransferenciaQr()))
            });
        }

        if (navegador != null) {
            navegador.actualizarEncabezadoYEstado();
        }
    }

    public void dialogoAbrirCaja() {
        String entrada = JOptionPane.showInputDialog(
                this,
                "Ingrese el fondo inicial de efectivo en el cajón ($):",
                "Abrir Turno de Caja",
                JOptionPane.QUESTION_MESSAGE);
        if (entrada == null) {
            return;
        }
        try {
            double monto = entrada.trim().isEmpty() ? 0.0 : Double.parseDouble(entrada.trim().replace(",", "."));
            if (monto == 0.0) {
                int confCero = JOptionPane.showConfirmDialog(
                        this,
                        "¿Seguro que desea abrir el turno de caja con $ 0.00 de fondo inicial?\n"
                                + "Si hay cambio físico en el cajón, conviene registrarlo ahora para que el arqueo cierre exacto.",
                        "Confirmar Apertura con $ 0.00",
                        JOptionPane.YES_NO_OPTION,
                        JOptionPane.WARNING_MESSAGE);
                if (confCero != JOptionPane.YES_OPTION) {
                    return;
                }
            }
            String rta = controlador.abrirTurnoCaja(monto);
            JOptionPane.showMessageDialog(this, rta);
            refrescarVista();
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "Ingrese un monto numérico válido (ej: 15000).");
        }
    }

    private void registrarMovimiento() {
        try {
            double monto = Double.parseDouble(txtMontoMov.getText().trim().replace(",", "."));
            String tipo = (String) cmbTipoMov.getSelectedItem();
            String concepto = txtConceptoMov.getText().trim();
            String rta = controlador.registrarMovimientoCaja(tipo, monto, concepto);
            if (rta.startsWith("OK:")) {
                txtMontoMov.setText("");
                txtConceptoMov.setText("");
                refrescarVista();
            } else {
                JOptionPane.showMessageDialog(this, rta, "Aviso", JOptionPane.WARNING_MESSAGE);
            }
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "Ingrese un monto válido para el movimiento.");
        }
    }

    private void dialogoCerrarCaja() {
        CajaTurno abierto = controlador.obtenerTurnoCajaAbierto();
        if (abierto == null) {
            return;
        }
        ResumenArqueoCaja arqueo = controlador.calcularArqueoTurno(abierto.getIdTurno());
        BigDecimal esperado = arqueo != null ? arqueo.getEfectivoEsperadoDecimal() : MonedaUtil.CERO_MONEDA;

        JTextField txtContado = new JTextField(esperado.toPlainString(), 14);
        txtContado.setFont(new Font("SansSerif", Font.BOLD, 16));
        JTextField txtObs = new JTextField(24);
        txtObs.setFont(EstiloUI.FUENTE_CAMPO);

        JPanel panel = new JPanel(new GridLayout(0, 1, 6, 6));
        JLabel lblEsp = new JLabel(String.format("Efectivo ESPERADO en cajón: $ %.2f", Double.valueOf(esperado.doubleValue())),
                SwingConstants.LEFT);
        lblEsp.setFont(new Font("SansSerif", Font.BOLD, 15));
        lblEsp.setForeground(EstiloUI.colorTextoExito());
        panel.add(lblEsp);
        panel.add(new JLabel("Efectivo CONTADO real ($):"));
        panel.add(txtContado);
        panel.add(new JLabel("Observaciones de cierre (opcional):"));
        panel.add(txtObs);

        int opt = JOptionPane.showConfirmDialog(this, panel,
                "Cerrar Turno de Caja #" + abierto.getIdTurno(),
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
        if (opt != JOptionPane.OK_OPTION) {
            return;
        }

        try {
            double contado = Double.parseDouble(txtContado.getText().trim().replace(",", "."));
            CajaTurno cerrado = controlador.cerrarTurnoCaja(contado, txtObs.getText().trim());
            if (cerrado != null) {
                ResumenArqueoCaja arqueoFinal = controlador.calcularArqueoTurno(cerrado.getIdTurno());
                String texto = controlador.formatearResumenArqueo(arqueoFinal);
                refrescarVista();

                String estadoDif = cerrado.getDiferenciaDecimal().compareTo(BigDecimal.ZERO) == 0
                        ? "CAJA CUADRADA ($0.00)"
                        : (cerrado.getDiferenciaDecimal().compareTo(BigDecimal.ZERO) > 0
                                ? String.format("SOBRANTE: +$ %.2f", Double.valueOf(cerrado.getDiferencia()))
                                : String.format("FALTANTE: -$ %.2f", Double.valueOf(Math.abs(cerrado.getDiferencia()))));

                int imp = JOptionPane.showConfirmDialog(this,
                        "Turno #" + cerrado.getIdTurno() + " cerrado correctamente.\n"
                                + "Resultado del arqueo: " + estadoDif + "\n\n"
                                + "¿Desea imprimir / guardar en PDF el comprobante de cierre?",
                        "Cierre de Caja Completado",
                        JOptionPane.YES_NO_OPTION);
                if (imp == JOptionPane.YES_OPTION) {
                    ejecutarImpresion(texto, "Cierre Caja Turno #" + cerrado.getIdTurno());
                }
            } else {
                JOptionPane.showMessageDialog(this, "No se pudo cerrar el turno de caja.", "Error", JOptionPane.ERROR_MESSAGE);
            }
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "Ingrese un monto numérico válido para el efectivo contado.");
        }
    }

    private void imprimirArqueoActual() {
        CajaTurno abierto = controlador.obtenerTurnoCajaAbierto();
        if (abierto == null) {
            return;
        }
        ResumenArqueoCaja arqueo = controlador.calcularArqueoTurno(abierto.getIdTurno());
        if (arqueo != null) {
            ejecutarImpresion(controlador.formatearResumenArqueo(arqueo), "Arqueo Parcial Turno #" + abierto.getIdTurno());
        }
    }

    private void verEImprimirTurnoHistorial() {
        int row = tablaHistorial.getSelectedRow();
        if (row < 0 || row >= historialCargado.size()) {
            JOptionPane.showMessageDialog(this, "Seleccione un turno del historial.");
            return;
        }
        CajaTurno t = historialCargado.get(row);
        ResumenArqueoCaja arqueo = controlador.calcularArqueoTurno(t.getIdTurno());
        if (arqueo == null) {
            return;
        }
        String texto = controlador.formatearResumenArqueo(arqueo);
        JTextArea area = EstiloUI.crearAreaTextoPunteado(texto, 22, 50);
        area.setEditable(false);
        area.setFont(new Font("Monospaced", Font.PLAIN, 13));
        Object[] opciones = new Object[] { "Imprimir / PDF", "Cerrar" };
        int r = JOptionPane.showOptionDialog(this, new JScrollPane(area),
                "Resumen Turno #" + t.getIdTurno(),
                JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE,
                null, opciones, opciones[1]);
        if (r == 0) {
            ejecutarImpresion(texto, "Arqueo Turno #" + t.getIdTurno());
        }
    }

    private void ejecutarImpresion(String texto, String nombreTrabajo) {
        try {
            controlador.imprimirComprobante(texto, nombreTrabajo);
        } catch (PrinterException ex) {
            JOptionPane.showMessageDialog(this,
                    "Error al enviar a la impresora: " + ex.getMessage(),
                    "Error de Impresión", JOptionPane.ERROR_MESSAGE);
        }
    }
}
