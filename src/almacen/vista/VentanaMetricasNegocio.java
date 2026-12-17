package almacen.vista;

import almacen.controlador.ControladorAlmacen;
import almacen.modelo.ResumenMetricaDia;
import almacen.modelo.ResumenProductoVenta;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.time.LocalDate;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableModel;

/**
 * Vista para "Obtener Métricas de Negocio" integrada en el CardLayout.
 */
public class VentanaMetricasNegocio extends JPanel {

    private final ControladorAlmacen controlador;
    private final VentanaMenuPrincipal navegador;
    private JLabel lblMontoDiario;
    private JLabel lblMontoSemanal;
    private JLabel lblMontoMensual;
    private JLabel lblMontoFiadoPendiente;
    private JTable tablaMenosVendidos;
    private DefaultTableModel modeloMenosVendidos;
    private JComboBox<String> cmbSemanasExistentes;
    private List<LocalDate> listaLunesSemanas;
    private JTable tablaSemana;
    private DefaultTableModel modeloSemana;
    private JLabel lblResultadoDiaMenosVendido;

    public VentanaMetricasNegocio(ControladorAlmacen controlador, VentanaMenuPrincipal navegador) {
        this.controlador = controlador;
        this.navegador = navegador;
        configurarPanel();
        inicializarComponentes();
        cargarTodasLasMetricas();
    }

    private void configurarPanel() {
        setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        setLayout(new BorderLayout(12, 12));
    }

    private void inicializarComponentes() {
        JPanel panelNorte = new JPanel(new BorderLayout());
        panelNorte.setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        panelNorte.setBorder(BorderFactory.createEmptyBorder(10, 16, 4, 16));

        JButton btnRefrescar = new JButton("Recalcular Métricas Ahora");
        btnRefrescar.setFont(EstiloUI.FUENTE_ETIQUETA);

        JPanel banner = EstiloUI.crearBarraEncabezadoSeccion(
                "MÉTRICAS E INDICADORES DE NEGOCIO DEL ALMACÉN",
                new ActionListener() {
                    @Override
                    public void actionPerformed(ActionEvent e) {
                        if (navegador != null) {
                            navegador.volverAtras();
                        }
                    }
                },
                btnRefrescar
        );
        panelNorte.add(banner, BorderLayout.CENTER);
        add(panelNorte, BorderLayout.NORTH);

        JPanel panelPrincipal = new JPanel(new BorderLayout(14, 14));
        panelPrincipal.setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        panelPrincipal.setBorder(BorderFactory.createEmptyBorder(4, 16, 16, 16));

        JPanel panelTarjetas = new JPanel(new GridLayout(1, 4, 14, 0));
        panelTarjetas.setBackground(EstiloUI.COLOR_FONDO_VENTANA);

        lblMontoDiario = new JLabel("$ 0.00", SwingConstants.CENTER);
        lblMontoSemanal = new JLabel("$ 0.00", SwingConstants.CENTER);
        lblMontoMensual = new JLabel("$ 0.00", SwingConstants.CENTER);
        lblMontoFiadoPendiente = new JLabel("$ 0.00", SwingConstants.CENTER);

        panelTarjetas.add(crearTarjetaKPI("MONTO DIARIO (HOY)", lblMontoDiario, new Color(25, 118, 210)));
        panelTarjetas.add(crearTarjetaKPI("MONTO SEMANAL (7 DÍAS)", lblMontoSemanal, new Color(46, 125, 50)));
        panelTarjetas.add(crearTarjetaKPI("MONTO MENSUAL (MES)", lblMontoMensual, new Color(106, 27, 154)));
        panelTarjetas.add(crearTarjetaKPI("FIADO PENDIENTE DE COBRO", lblMontoFiadoPendiente, new Color(198, 40, 40)));

        panelPrincipal.add(panelTarjetas, BorderLayout.NORTH);

        JPanel panelTablas = new JPanel(new GridLayout(1, 2, 16, 0));
        panelTablas.setBackground(EstiloUI.COLOR_FONDO_VENTANA);

        JPanel panelIzq = new JPanel(new BorderLayout(8, 8));
        panelIzq.setBackground(Color.WHITE);
        panelIzq.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createLineBorder(EstiloUI.COLOR_BOTON_ADVERTENCIA, 2),
                " Ranking de Productos Menos Vendidos (De menor a mayor rotación) "));

        String[] colsProd = new String[] {
            "Código", "Producto", "Stock Actual", "Ventas Reg.", "Total Generado ($)"
        };
        modeloMenosVendidos = new DefaultTableModel(colsProd, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        tablaMenosVendidos = new JTable(modeloMenosVendidos);
        EstiloUI.configurarTabla(tablaMenosVendidos);
        panelIzq.add(new JScrollPane(tablaMenosVendidos), BorderLayout.CENTER);

        JPanel panelDer = new JPanel(new BorderLayout(8, 8));
        panelDer.setBackground(Color.WHITE);
        panelDer.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createLineBorder(EstiloUI.COLOR_BOTON_PRIMARIO, 2),
                " Análisis de Semana Existente: Día de la Semana Menos Vendido "));

        JPanel panelSelectorSemana = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 6));
        panelSelectorSemana.setOpaque(false);
        panelSelectorSemana.add(new JLabel("Semana a analizar:"));
        cmbSemanasExistentes = new JComboBox<>();
        cmbSemanasExistentes.setFont(EstiloUI.FUENTE_SUBTITULO);
        JButton btnAnalizarSemana = new JButton("Analizar Semana");
        btnAnalizarSemana.setFont(EstiloUI.FUENTE_ETIQUETA);
        panelSelectorSemana.add(cmbSemanasExistentes);
        panelSelectorSemana.add(btnAnalizarSemana);

        panelDer.add(panelSelectorSemana, BorderLayout.NORTH);

        String[] colsSem = new String[] {
            "Día de la Semana", "Fecha", "Tickets Emitidos", "Ítems Vendidos", "Monto Total del Día ($)"
        };
        modeloSemana = new DefaultTableModel(colsSem, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        tablaSemana = new JTable(modeloSemana);
        EstiloUI.configurarTabla(tablaSemana);
        panelDer.add(new JScrollPane(tablaSemana), BorderLayout.CENTER);

        lblResultadoDiaMenosVendido = new JLabel("Día menos vendido: —", SwingConstants.CENTER);
        lblResultadoDiaMenosVendido.setFont(new Font("SansSerif", Font.BOLD, 16));
        lblResultadoDiaMenosVendido.setOpaque(true);
        lblResultadoDiaMenosVendido.setBackground(new Color(255, 243, 224));
        lblResultadoDiaMenosVendido.setForeground(new Color(198, 40, 40));
        lblResultadoDiaMenosVendido.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        panelDer.add(lblResultadoDiaMenosVendido, BorderLayout.SOUTH);

        panelTablas.add(panelIzq);
        panelTablas.add(panelDer);

        panelPrincipal.add(panelTablas, BorderLayout.CENTER);
        add(panelPrincipal, BorderLayout.CENTER);

        btnRefrescar.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                cargarTodasLasMetricas();
            }
        });

        btnAnalizarSemana.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                actualizarTablaSemanaSeleccionada();
            }
        });

        cmbSemanasExistentes.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                actualizarTablaSemanaSeleccionada();
            }
        });
    }

    public void alMostrarPanel() {
        cargarTodasLasMetricas();
    }

    private JPanel crearTarjetaKPI(String titulo, JLabel lblValor, Color colorBorde) {
        JPanel card = new JPanel(new BorderLayout(6, 6));
        card.setBackground(Color.WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(colorBorde, 2),
                BorderFactory.createEmptyBorder(10, 12, 10, 12)
        ));
        JLabel lblTit = new JLabel(titulo, SwingConstants.CENTER);
        lblTit.setFont(new Font("SansSerif", Font.BOLD, 14));
        lblTit.setForeground(colorBorde);

        lblValor.setFont(new Font("SansSerif", Font.BOLD, 25));
        lblValor.setForeground(Color.DARK_GRAY);

        card.add(lblTit, BorderLayout.NORTH);
        card.add(lblValor, BorderLayout.CENTER);
        return card;
    }

    private void cargarTodasLasMetricas() {
        lblMontoDiario.setText(String.format("$ %.2f", controlador.obtenerMontoDiarioHoy()));
        lblMontoSemanal.setText(String.format("$ %.2f", controlador.obtenerMontoSemanalActual()));
        lblMontoMensual.setText(String.format("$ %.2f", controlador.obtenerMontoMensualActual()));
        lblMontoFiadoPendiente.setText(String.format("$ %.2f", controlador.obtenerTotalFiadoPendiente()));

        modeloMenosVendidos.setRowCount(0);
        List<ResumenProductoVenta> menosVendidos = controlador.obtenerProductosMenosVendidos(25);
        for (int i = 0; i < menosVendidos.size(); i++) {
            ResumenProductoVenta r = menosVendidos.get(i);
            modeloMenosVendidos.addRow(new Object[] {
                r.getCodigoBarras(),
                r.getNombre(),
                String.format("%.2f", r.getStockActual()),
                Integer.valueOf(r.getUnidadesVendidas()),
                String.format("$ %.2f", r.getMontoTotalGenerado())
            });
        }

        listaLunesSemanas = controlador.obtenerSemanasDisponiblesParaAnalisis();
        cmbSemanasExistentes.removeAllItems();
        for (int i = 0; i < listaLunesSemanas.size(); i++) {
            LocalDate lunes = listaLunesSemanas.get(i);
            LocalDate domingo = lunes.plusDays(6);
            cmbSemanasExistentes.addItem("Semana del " + lunes.toString() + " al " + domingo.toString());
        }
        if (!listaLunesSemanas.isEmpty()) {
            cmbSemanasExistentes.setSelectedIndex(0);
        }
        actualizarTablaSemanaSeleccionada();
    }

    private void actualizarTablaSemanaSeleccionada() {
        int idx = cmbSemanasExistentes.getSelectedIndex();
        if (idx < 0 || listaLunesSemanas == null || idx >= listaLunesSemanas.size()) {
            return;
        }
        LocalDate lunesElegido = listaLunesSemanas.get(idx);
        List<ResumenMetricaDia> desglose = controlador.obtenerDesgloseDeSemana(lunesElegido);

        modeloSemana.setRowCount(0);
        for (int i = 0; i < desglose.size(); i++) {
            ResumenMetricaDia d = desglose.get(i);
            modeloSemana.addRow(new Object[] {
                d.getNombreDia(),
                d.getFecha().toString(),
                Integer.valueOf(d.getCantidadTickets()),
                Integer.valueOf(d.getUnidadesVendidas()),
                String.format("$ %.2f", d.getMontoTotal())
            });
        }

        ResumenMetricaDia peorDia = controlador.determinarDiaMenosVendido(desglose);
        if (peorDia != null) {
            lblResultadoDiaMenosVendido.setText(
                    "DÍA MENOS VENDIDO: " + peorDia.getNombreDia().toUpperCase()
                    + " (" + peorDia.getFecha().toString() + ") — Recaudación: $"
                    + String.format("%.2f", peorDia.getMontoTotal())
                    + " (" + peorDia.getCantidadTickets() + " ventas)");
        }
    }
}
