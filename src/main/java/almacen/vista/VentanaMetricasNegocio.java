package almacen.vista;

import almacen.controlador.ControladorAlmacen;
import almacen.modelo.ResumenMetricaDia;
import almacen.modelo.ResumenProductoVenta;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.GridLayout;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableModel;

/**
 * Vista de "Métricas y Reportes de Negocio" con períodos explícitos de inicio y cierre,
 * rankings de Productos Más Vendidos y Menos Vendidos, y selectores elásticos adaptados
 * para pantallas de notebooks de 14 pulgadas.
 */
public class VentanaMetricasNegocio extends JPanel {

    private static final DateTimeFormatter FMT_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter FMT_FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final ControladorAlmacen controlador;
    private final VentanaMenuPrincipal navegador;

    private JLabel lblMontoDiario;
    private JLabel lblGananciaDiaria;
    private JLabel lblPeriodoDiario;
    private JLabel lblMontoSemanal;
    private JLabel lblGananciaSemanal;
    private JLabel lblPeriodoSemanal;
    private JLabel lblMontoMensual;
    private JLabel lblGananciaMensual;
    private JLabel lblPeriodoMensual;
    private JLabel lblMontoFiadoPendiente;
    private JLabel lblGananciaFiadoNota;
    private JLabel lblPeriodoFiado;

    private JComboBox<String> cmbPeriodoRanking;
    private JLabel lblDetallePeriodoRanking;
    private JTable tablaMasVendidos;
    private DefaultTableModel modeloMasVendidos;
    private JTable tablaMasRentables;
    private DefaultTableModel modeloMasRentables;
    private JTable tablaMenosVendidos;
    private DefaultTableModel modeloMenosVendidos;

    private JComboBox<String> cmbSemanasExistentes;
    private JLabel lblRangoExactoSemana;
    private List<LocalDate> listaLunesSemanas;
    private JTable tablaSemana;
    private DefaultTableModel modeloSemana;
    private JLabel lblResultadoDiaMasVendido;
    private JLabel lblResultadoDiaMenosVendido;

    private boolean actualizandoCombos = false;

    public VentanaMetricasNegocio(ControladorAlmacen controlador, VentanaMenuPrincipal navegador) {
        this.controlador = controlador;
        this.navegador = navegador;
        configurarPanel();
        inicializarComponentes();
        cargarTodasLasMetricas();
    }

    private void configurarPanel() {
        setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        setLayout(new BorderLayout(8, 8));
    }

    private void inicializarComponentes() {
        JPanel panelNorte = new JPanel(new BorderLayout());
        panelNorte.setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        panelNorte.setBorder(BorderFactory.createEmptyBorder(8, 12, 2, 12));

        JButton btnRefrescar = new JButton("Recalcular Métricas");
        btnRefrescar.setFont(EstiloUI.FUENTE_ETIQUETA);

        JPanel banner = EstiloUI.crearBarraEncabezadoSeccion(
                "MÉTRICAS Y REPORTES DE NEGOCIO",
                e -> {
                    if (navegador != null) {
                        navegador.volverAtras();
                    }
                },
                btnRefrescar
        );
        panelNorte.add(banner, BorderLayout.CENTER);
        add(panelNorte, BorderLayout.NORTH);

        JPanel panelPrincipal = new JPanel(new BorderLayout(10, 10));
        panelPrincipal.setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        panelPrincipal.setBorder(BorderFactory.createEmptyBorder(2, 12, 12, 12));

        // 1. TARJETAS KPI CON FECHA Y HORA EXPLÍCITA DE INICIO Y CIERRE DE CADA CONTEO
        JPanel panelTarjetas = new JPanel(new GridLayout(1, 4, 10, 0));
        panelTarjetas.setBackground(EstiloUI.COLOR_FONDO_VENTANA);

        lblMontoDiario = new JLabel("$ 0.00", SwingConstants.CENTER);
        lblGananciaDiaria = new JLabel("Ganancia real: $ 0.00", SwingConstants.CENTER);
        lblPeriodoDiario = new JLabel("—", SwingConstants.CENTER);

        lblMontoSemanal = new JLabel("$ 0.00", SwingConstants.CENTER);
        lblGananciaSemanal = new JLabel("Ganancia real: $ 0.00", SwingConstants.CENTER);
        lblPeriodoSemanal = new JLabel("—", SwingConstants.CENTER);

        lblMontoMensual = new JLabel("$ 0.00", SwingConstants.CENTER);
        lblGananciaMensual = new JLabel("Ganancia real: $ 0.00", SwingConstants.CENTER);
        lblPeriodoMensual = new JLabel("—", SwingConstants.CENTER);

        lblMontoFiadoPendiente = new JLabel("$ 0.00", SwingConstants.CENTER);
        lblGananciaFiadoNota = new JLabel("Cuentas corrientes activas", SwingConstants.CENTER);
        lblPeriodoFiado = new JLabel("—", SwingConstants.CENTER);

        panelTarjetas.add(crearTarjetaKPI(
                "RECAUDACIÓN DIARIA (HOY)", lblMontoDiario, lblGananciaDiaria, lblPeriodoDiario, new Color(25, 118, 210)));
        panelTarjetas.add(crearTarjetaKPI(
                "SEMANAL (LUN–DOM)", lblMontoSemanal, lblGananciaSemanal, lblPeriodoSemanal, new Color(46, 125, 50)));
        panelTarjetas.add(crearTarjetaKPI(
                "MENSUAL (MES ACTUAL)", lblMontoMensual, lblGananciaMensual, lblPeriodoMensual, new Color(106, 27, 154)));
        panelTarjetas.add(crearTarjetaKPI(
                "FIADO PENDIENTE", lblMontoFiadoPendiente, lblGananciaFiadoNota, lblPeriodoFiado, new Color(198, 40, 40)));

        panelPrincipal.add(panelTarjetas, BorderLayout.NORTH);

        // 2. PANELES CENTRALES: Izquierda (Rankings Más y Menos Vendidos) | Derecha (Desglose Semanal)
        JPanel panelTablas = new JPanel(new GridLayout(1, 2, 12, 0));
        panelTablas.setBackground(EstiloUI.COLOR_FONDO_VENTANA);

        // ================= PANEL IZQUIERDO: RANKING MÁS VENDIDOS Y MENOS VENDIDOS =================
        JPanel panelIzq = new JPanel(new BorderLayout(6, 6));
        panelIzq.setBackground(Color.WHITE);
        panelIzq.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder(
                        BorderFactory.createLineBorder(EstiloUI.COLOR_BOTON_ADVERTENCIA, 2),
                        " Ranking de Rotación de Productos (Más y Menos Vendidos) "),
                BorderFactory.createEmptyBorder(4, 8, 8, 8)
        ));

        JPanel panelFiltroRanking = new JPanel(new BorderLayout(0, 4));
        panelFiltroRanking.setBackground(new Color(248, 250, 253));
        panelFiltroRanking.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(210, 220, 232), 1),
                BorderFactory.createEmptyBorder(6, 8, 6, 8)
        ));

        JPanel filaComboRanking = new JPanel(new BorderLayout(8, 0));
        filaComboRanking.setOpaque(false);
        JLabel lblPerRank = new JLabel("Período del Ranking:");
        lblPerRank.setFont(EstiloUI.FUENTE_ETIQUETA);
        cmbPeriodoRanking = new JComboBox<>(new String[] {
            "Mes Actual",
            "Semana Seleccionada (Lun a Dom)",
            "Hoy (Día Actual)",
            "Histórico Completo"
        });
        cmbPeriodoRanking.setFont(new Font("SansSerif", Font.BOLD, 13));
        filaComboRanking.add(lblPerRank, BorderLayout.WEST);
        filaComboRanking.add(cmbPeriodoRanking, BorderLayout.CENTER);

        lblDetallePeriodoRanking = new JLabel("Conteo: —");
        lblDetallePeriodoRanking.setFont(new Font("SansSerif", Font.BOLD, 12));
        lblDetallePeriodoRanking.setForeground(new Color(25, 118, 210));

        panelFiltroRanking.add(filaComboRanking, BorderLayout.NORTH);
        panelFiltroRanking.add(lblDetallePeriodoRanking, BorderLayout.SOUTH);
        panelIzq.add(panelFiltroRanking, BorderLayout.NORTH);

        JTabbedPane tabsRanking = new JTabbedPane();
        tabsRanking.setFont(new Font("SansSerif", Font.BOLD, 13));

        String[] colsMas = new String[] {
            "#", "Producto", "Rubro", "Ventas", "Total ($)", "Ganancia ($)"
        };
        modeloMasVendidos = new DefaultTableModel(colsMas, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        tablaMasVendidos = EstiloUI.crearTabla(modeloMasVendidos);
        EstiloUI.configurarTabla(tablaMasVendidos);
        tablaMasVendidos.getColumnModel().getColumn(0).setMaxWidth(40);
        tablaMasVendidos.getColumnModel().getColumn(1).setPreferredWidth(180);

        String[] colsRent = new String[] {
            "#", "Producto", "Rubro", "Ventas", "Facturado ($)", "Ganancia ($)"
        };
        modeloMasRentables = new DefaultTableModel(colsRent, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        tablaMasRentables = EstiloUI.crearTabla(modeloMasRentables);
        EstiloUI.configurarTabla(tablaMasRentables);
        tablaMasRentables.getColumnModel().getColumn(0).setMaxWidth(40);
        tablaMasRentables.getColumnModel().getColumn(1).setPreferredWidth(180);

        String[] colsMenos = new String[] {
            "#", "Producto", "Stock Actual", "Ventas", "Total ($)"
        };
        modeloMenosVendidos = new DefaultTableModel(colsMenos, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        tablaMenosVendidos = EstiloUI.crearTabla(modeloMenosVendidos);
        EstiloUI.configurarTabla(tablaMenosVendidos);
        tablaMenosVendidos.getColumnModel().getColumn(0).setMaxWidth(42);
        tablaMenosVendidos.getColumnModel().getColumn(1).setPreferredWidth(210);

        tabsRanking.addTab("Más Vendidos", new JScrollPane(tablaMasVendidos));
        tabsRanking.addTab("Más Rentables ($)", new JScrollPane(tablaMasRentables));
        tabsRanking.addTab("Menos Vendidos", new JScrollPane(tablaMenosVendidos));
        panelIzq.add(tabsRanking, BorderLayout.CENTER);

        // ================= PANEL DERECHO: ANÁLISIS SEMANAL CON RANGO EXACTO =================
        JPanel panelDer = new JPanel(new BorderLayout(6, 6));
        panelDer.setBackground(Color.WHITE);
        panelDer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder(
                        BorderFactory.createLineBorder(EstiloUI.COLOR_BOTON_PRIMARIO, 2),
                        " Desglose Diario por Semana Calendario (Lunes a Domingo) "),
                BorderFactory.createEmptyBorder(4, 8, 8, 8)
        ));

        JPanel panelCabeceraSemana = new JPanel(new BorderLayout(0, 4));
        panelCabeceraSemana.setBackground(new Color(248, 250, 253));
        panelCabeceraSemana.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(210, 220, 232), 1),
                BorderFactory.createEmptyBorder(6, 8, 6, 8)
        ));

        JPanel panelSelectorSemana = new JPanel(new BorderLayout(8, 0));
        panelSelectorSemana.setOpaque(false);
        JLabel lblSem = new JLabel("Semana:");
        lblSem.setFont(EstiloUI.FUENTE_ETIQUETA);
        cmbSemanasExistentes = new JComboBox<>();
        cmbSemanasExistentes.setFont(new Font("SansSerif", Font.BOLD, 13));
        panelSelectorSemana.add(lblSem, BorderLayout.WEST);
        panelSelectorSemana.add(cmbSemanasExistentes, BorderLayout.CENTER);

        lblRangoExactoSemana = new JLabel("Período exacto: —");
        lblRangoExactoSemana.setFont(new Font("SansSerif", Font.BOLD, 12));
        lblRangoExactoSemana.setForeground(new Color(25, 118, 210));

        panelCabeceraSemana.add(panelSelectorSemana, BorderLayout.NORTH);
        panelCabeceraSemana.add(lblRangoExactoSemana, BorderLayout.SOUTH);
        panelDer.add(panelCabeceraSemana, BorderLayout.NORTH);

        String[] colsSem = new String[] {
            "Día", "Fecha", "Tickets", "Recaudado ($)", "Ganancia ($)"
        };
        modeloSemana = new DefaultTableModel(colsSem, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        tablaSemana = EstiloUI.crearTabla(modeloSemana);
        EstiloUI.configurarTabla(tablaSemana);
        panelDer.add(new JScrollPane(tablaSemana), BorderLayout.CENTER);

        JPanel panelResumenDias = new JPanel(new GridLayout(2, 1, 4, 4));
        panelResumenDias.setOpaque(false);

        lblResultadoDiaMasVendido = new JLabel("Día más fuerte: —", SwingConstants.CENTER);
        lblResultadoDiaMasVendido.setFont(new Font("SansSerif", Font.BOLD, 13));
        lblResultadoDiaMasVendido.setOpaque(true);
        lblResultadoDiaMasVendido.setBackground(new Color(232, 245, 233));
        lblResultadoDiaMasVendido.setForeground(new Color(27, 94, 32));
        lblResultadoDiaMasVendido.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));

        lblResultadoDiaMenosVendido = new JLabel("Día más flojo: —", SwingConstants.CENTER);
        lblResultadoDiaMenosVendido.setFont(new Font("SansSerif", Font.BOLD, 13));
        lblResultadoDiaMenosVendido.setOpaque(true);
        lblResultadoDiaMenosVendido.setBackground(new Color(255, 243, 224));
        lblResultadoDiaMenosVendido.setForeground(new Color(198, 40, 40));
        lblResultadoDiaMenosVendido.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));

        panelResumenDias.add(lblResultadoDiaMasVendido);
        panelResumenDias.add(lblResultadoDiaMenosVendido);
        panelDer.add(panelResumenDias, BorderLayout.SOUTH);

        panelTablas.add(panelIzq);
        panelTablas.add(panelDer);

        panelPrincipal.add(panelTablas, BorderLayout.CENTER);
        add(panelPrincipal, BorderLayout.CENTER);

        btnRefrescar.addActionListener(e -> cargarTodasLasMetricas());

        cmbSemanasExistentes.addActionListener(e -> {
            if (!actualizandoCombos) {
                actualizarTablaSemanaSeleccionada();
                if (cmbPeriodoRanking.getSelectedIndex() == 1) {
                    actualizarTablasRankingProductos();
                }
            }
        });

        cmbPeriodoRanking.addActionListener(e -> {
            if (!actualizandoCombos) {
                actualizarTablasRankingProductos();
            }
        });
    }

    public void alMostrarPanel() {
        cargarTodasLasMetricas();
    }

    private JPanel crearTarjetaKPI(String titulo, JLabel lblValor, JLabel lblGanancia,
                                   JLabel lblSubPeriodo, Color colorBorde) {
        JPanel card = new JPanel(new BorderLayout(2, 2));
        card.setBackground(Color.WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(colorBorde, 2),
                BorderFactory.createEmptyBorder(6, 8, 6, 8)
        ));
        JLabel lblTit = new JLabel(titulo, SwingConstants.CENTER);
        lblTit.setFont(new Font("SansSerif", Font.BOLD, 12));
        lblTit.setForeground(colorBorde);

        lblValor.setFont(new Font("SansSerif", Font.BOLD, 21));
        lblValor.setForeground(Color.DARK_GRAY);

        lblGanancia.setFont(new Font("SansSerif", Font.BOLD, 12));
        lblGanancia.setForeground(EstiloUI.colorTextoExito());

        lblSubPeriodo.setFont(new Font("SansSerif", Font.PLAIN, 11));
        lblSubPeriodo.setForeground(new Color(80, 90, 105));

        JPanel centroKpi = new JPanel(new GridLayout(2, 1, 0, 1));
        centroKpi.setOpaque(false);
        centroKpi.add(lblValor);
        centroKpi.add(lblGanancia);

        card.add(lblTit, BorderLayout.NORTH);
        card.add(centroKpi, BorderLayout.CENTER);
        card.add(lblSubPeriodo, BorderLayout.SOUTH);
        return card;
    }

    private String formatearGananciaYMargen(double facturado, double ganancia) {
        if (facturado <= 0.0) {
            return String.format("Ganancia real: $ %.2f", Double.valueOf(ganancia));
        }
        double pctSobreVenta = (ganancia / facturado) * 100.0;
        return String.format("Ganancia real: $ %.2f (%.1f%%)",
                Double.valueOf(ganancia), Double.valueOf(pctSobreVenta));
    }

    private void cargarTodasLasMetricas() {
        actualizandoCombos = true;
        try {
            LocalDate hoy = LocalDate.now();
            LocalDate lunesActual = hoy.minusDays(hoy.getDayOfWeek().getValue() - 1);
            LocalDate domingoActual = lunesActual.plusDays(6);
            LocalDate primerDiaMes = LocalDate.of(hoy.getYear(), hoy.getMonthValue(), 1);
            LocalDate ultimoDiaMes = primerDiaMes.plusMonths(1).minusDays(1);

            double montoDiario = controlador.obtenerMontoDiarioHoy();
            double ganDiaria = controlador.obtenerGananciaDiariaHoy();
            lblMontoDiario.setText(String.format("$ %.2f", Double.valueOf(montoDiario)));
            lblGananciaDiaria.setText(formatearGananciaYMargen(montoDiario, ganDiaria));
            lblGananciaDiaria.setForeground(EstiloUI.colorTextoExito());
            lblPeriodoDiario.setText(hoy.format(FMT_FECHA) + " 00:00 → 23:59 hs");

            double montoSemanal = controlador.obtenerMontoSemanalActual();
            double ganSemanal = controlador.obtenerGananciaSemanalActual();
            lblMontoSemanal.setText(String.format("$ %.2f", Double.valueOf(montoSemanal)));
            lblGananciaSemanal.setText(formatearGananciaYMargen(montoSemanal, ganSemanal));
            lblGananciaSemanal.setForeground(EstiloUI.colorTextoExito());
            lblPeriodoSemanal.setText("Lun " + lunesActual.format(FMT_FECHA)
                    + " → Dom " + domingoActual.format(FMT_FECHA));

            double montoMensual = controlador.obtenerMontoMensualActual();
            double ganMensual = controlador.obtenerGananciaMensualActual();
            lblMontoMensual.setText(String.format("$ %.2f", Double.valueOf(montoMensual)));
            lblGananciaMensual.setText(formatearGananciaYMargen(montoMensual, ganMensual));
            lblGananciaMensual.setForeground(EstiloUI.colorTextoExito());
            lblPeriodoMensual.setText(primerDiaMes.format(FMT_FECHA)
                    + " 00:00 → " + ultimoDiaMes.format(FMT_FECHA) + " 23:59");

            lblMontoFiadoPendiente.setText(String.format("$ %.2f", Double.valueOf(controlador.obtenerTotalFiadoPendiente())));
            lblGananciaFiadoNota.setForeground(EstiloUI.colorTextoSecundario());
            lblPeriodoFiado.setText("Al " + LocalDateTime.now().format(FMT_FECHA_HORA) + " hs");

            listaLunesSemanas = controlador.obtenerSemanasDisponiblesParaAnalisis();
            cmbSemanasExistentes.removeAllItems();
            for (int i = 0; i < listaLunesSemanas.size(); i++) {
                LocalDate lunes = listaLunesSemanas.get(i);
                LocalDate domingo = lunes.plusDays(6);
                cmbSemanasExistentes.addItem("Lun " + lunes.format(FMT_FECHA) + " al Dom " + domingo.format(FMT_FECHA));
            }
            if (!listaLunesSemanas.isEmpty()) {
                cmbSemanasExistentes.setSelectedIndex(0);
            }
        } finally {
            actualizandoCombos = false;
        }

        actualizarTablaSemanaSeleccionada();
        actualizarTablasRankingProductos();
    }

    private void actualizarTablasRankingProductos() {
        LocalDate hoy = LocalDate.now();
        int modoPeriodo = cmbPeriodoRanking.getSelectedIndex();
        LocalDate inicio = null;
        LocalDate fin = null;

        if (modoPeriodo == 0) {
            inicio = LocalDate.of(hoy.getYear(), hoy.getMonthValue(), 1);
            fin = inicio.plusMonths(1).minusDays(1);
            lblDetallePeriodoRanking.setText("Conteo: " + inicio.format(FMT_FECHA)
                    + " 00:00:00 → " + fin.format(FMT_FECHA) + " 23:59:59");
        } else if (modoPeriodo == 1) {
            int idxSem = cmbSemanasExistentes.getSelectedIndex();
            if (idxSem >= 0 && listaLunesSemanas != null && idxSem < listaLunesSemanas.size()) {
                inicio = listaLunesSemanas.get(idxSem);
            } else {
                inicio = hoy.minusDays(hoy.getDayOfWeek().getValue() - 1);
            }
            fin = inicio.plusDays(6);
            lblDetallePeriodoRanking.setText("Conteo: Lun " + inicio.format(FMT_FECHA)
                    + " 00:00:00 → Dom " + fin.format(FMT_FECHA) + " 23:59:59");
        } else if (modoPeriodo == 2) {
            inicio = hoy;
            fin = hoy;
            lblDetallePeriodoRanking.setText("Conteo: " + hoy.format(FMT_FECHA)
                    + " 00:00:00 → 23:59:59");
        } else {
            lblDetallePeriodoRanking.setText("Conteo: Todas las ventas históricas registradas");
        }

        modeloMasVendidos.setRowCount(0);
        List<ResumenProductoVenta> masVendidos = controlador.obtenerProductosMasVendidosEnPeriodo(inicio, fin, 30);
        for (int i = 0; i < masVendidos.size(); i++) {
            ResumenProductoVenta r = masVendidos.get(i);
            modeloMasVendidos.addRow(new Object[] {
                Integer.valueOf(i + 1),
                r.getNombre(),
                r.getCategoria(),
                Integer.valueOf(r.getUnidadesVendidas()),
                String.format("$ %.2f", Double.valueOf(r.getMontoTotalGenerado())),
                String.format("$ %.2f", Double.valueOf(r.getGananciaNetaGenerada()))
            });
        }

        modeloMasRentables.setRowCount(0);
        List<ResumenProductoVenta> masRentables = controlador.obtenerProductosMasRentablesEnPeriodo(inicio, fin, 30);
        for (int i = 0; i < masRentables.size(); i++) {
            ResumenProductoVenta r = masRentables.get(i);
            modeloMasRentables.addRow(new Object[] {
                Integer.valueOf(i + 1),
                r.getNombre(),
                r.getCategoria(),
                Integer.valueOf(r.getUnidadesVendidas()),
                String.format("$ %.2f", Double.valueOf(r.getMontoTotalGenerado())),
                String.format("$ %.2f", Double.valueOf(r.getGananciaNetaGenerada()))
            });
        }

        modeloMenosVendidos.setRowCount(0);
        List<ResumenProductoVenta> menosVendidos = controlador.obtenerProductosMenosVendidosEnPeriodo(inicio, fin, 30);
        for (int i = 0; i < menosVendidos.size(); i++) {
            ResumenProductoVenta r = menosVendidos.get(i);
            modeloMenosVendidos.addRow(new Object[] {
                Integer.valueOf(i + 1),
                r.getNombre(),
                String.format("%.2f", Double.valueOf(r.getStockActual())),
                Integer.valueOf(r.getUnidadesVendidas()),
                String.format("$ %.2f", Double.valueOf(r.getMontoTotalGenerado()))
            });
        }
    }

    private void actualizarTablaSemanaSeleccionada() {
        int idx = cmbSemanasExistentes.getSelectedIndex();
        if (idx < 0 || listaLunesSemanas == null || idx >= listaLunesSemanas.size()) {
            return;
        }
        LocalDate lunesElegido = listaLunesSemanas.get(idx);
        LocalDate domingoElegido = lunesElegido.plusDays(6);
        lblRangoExactoSemana.setText("Conteo: Lun " + lunesElegido.format(FMT_FECHA)
                + " 00:00:00 → Dom " + domingoElegido.format(FMT_FECHA) + " 23:59:59");

        List<ResumenMetricaDia> desglose = controlador.obtenerDesgloseDeSemana(lunesElegido);

        modeloSemana.setRowCount(0);
        for (int i = 0; i < desglose.size(); i++) {
            ResumenMetricaDia d = desglose.get(i);
            modeloSemana.addRow(new Object[] {
                d.getNombreDia(),
                d.getFecha().format(FMT_FECHA),
                Integer.valueOf(d.getCantidadTickets()),
                String.format("$ %.2f", Double.valueOf(d.getMontoTotal())),
                String.format("$ %.2f", Double.valueOf(d.getGananciaNeta()))
            });
        }

        ResumenMetricaDia mejorDia = controlador.determinarDiaMasVendido(desglose);
        if (mejorDia != null) {
            lblResultadoDiaMasVendido.setText(String.format(
                    "MAYOR VENTA: %s (%s) — $ %.2f (%d tickets)",
                    mejorDia.getNombreDia().toUpperCase(),
                    mejorDia.getFecha().format(FMT_FECHA),
                    Double.valueOf(mejorDia.getMontoTotal()),
                    Integer.valueOf(mejorDia.getCantidadTickets())));
        }

        ResumenMetricaDia peorDia = controlador.determinarDiaMenosVendido(desglose);
        if (peorDia != null) {
            lblResultadoDiaMenosVendido.setText(String.format(
                    "MENOR VENTA: %s (%s) — $ %.2f (%d tickets)",
                    peorDia.getNombreDia().toUpperCase(),
                    peorDia.getFecha().format(FMT_FECHA),
                    Double.valueOf(peorDia.getMontoTotal()),
                    Integer.valueOf(peorDia.getCantidadTickets())));
        }
    }
}
