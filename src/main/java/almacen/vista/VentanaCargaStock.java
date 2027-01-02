package almacen.vista;

import almacen.controlador.ControladorAlmacen;
import almacen.modelo.ModoImportacionCatalogo;
import almacen.modelo.ModoRedondeoPrecio;
import almacen.modelo.Producto;
import almacen.util.FilaCargaStock;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;

/**
 * Vista para "Carga de Stock e Importación Masiva de Catálogo" (Manual o Planilla .xlsx / .csv)
 * adaptada con layouts elásticos para notebooks de 14 pulgadas y soporte completo de tema Claro/Oscuro.
 */
public class VentanaCargaStock extends JPanel {

    private final ControladorAlmacen controlador;
    private final VentanaMenuPrincipal navegador;

    // Opción 1: Carga manual
    private JTextField txtCodigoManual;
    private JTextField txtCantidadManual;
    private JTextField txtObservacionManual;
    private JLabel lblProductoDetectado;

    // Opción 2: Importación masiva de catálogo y stock
    private JComboBox<ModoImportacionCatalogo> cmbModoImportacion;
    private JCheckBox chkCalcularVentaDesdeCompra;
    private JTextField txtPorcentajeGananciaDefecto;
    private JComboBox<ModoRedondeoPrecio> cmbModoRedondeo;
    private JLabel lblResumenImportacion;
    private JTable tablaPreviewExcel;
    private DefaultTableModel modeloTablaExcel;
    private List<FilaCargaStock> filasPendientesExcel;
    private String nombreArchivoActual;
    private boolean actualizandoControles;

    public VentanaCargaStock(ControladorAlmacen controlador, VentanaMenuPrincipal navegador) {
        this.controlador = controlador;
        this.navegador = navegador;
        this.filasPendientesExcel = new ArrayList<>();
        this.nombreArchivoActual = "";
        this.actualizandoControles = false;
        configurarPanel();
        inicializarComponentes();
    }

    private void configurarPanel() {
        setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        setLayout(new BorderLayout(8, 8));
    }

    private void inicializarComponentes() {
        JPanel panelNorte = new JPanel(new BorderLayout());
        panelNorte.setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        panelNorte.setBorder(BorderFactory.createEmptyBorder(8, 12, 2, 12));

        JPanel banner = EstiloUI.crearBarraEncabezadoSeccion(
                "CARGA DE STOCK E IMPORTACIÓN DE CATÁLOGO",
                e -> {
                    if (navegador != null) {
                        navegador.volverAtras();
                    }
                },
                null
        );
        panelNorte.add(banner, BorderLayout.CENTER);
        add(panelNorte, BorderLayout.NORTH);

        JPanel panelCuerpo = new JPanel(new BorderLayout(10, 10));
        panelCuerpo.setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        panelCuerpo.setBorder(BorderFactory.createEmptyBorder(2, 12, 12, 12));

        // 1. SECCIÓN SUPERIOR: Carga Manual
        JPanel panelManual = construirPanelCargaManual();
        panelCuerpo.add(panelManual, BorderLayout.NORTH);

        // 2. SECCIÓN CENTRAL E INFERIOR: Importación Masiva de Catálogo y Stock (.xlsx / .csv)
        JPanel panelExcel = construirPanelImportacionMasiva();
        panelCuerpo.add(panelExcel, BorderLayout.CENTER);

        add(panelCuerpo, BorderLayout.CENTER);
    }

    private JPanel construirPanelCargaManual() {
        JPanel panelManual = new JPanel(new BorderLayout(12, 6));
        panelManual.setBackground(Color.WHITE);
        panelManual.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder(
                        BorderFactory.createLineBorder(EstiloUI.COLOR_BOTON_PRIMARIO, 2),
                        " OPCIÓN 1: Carga Manual de Stock por Código de Barras "),
                BorderFactory.createEmptyBorder(6, 10, 8, 10)
        ));

        JPanel grillaCamposManual = new JPanel(new GridBagLayout());
        grillaCamposManual.setOpaque(false);

        JLabel lblCod = new JLabel("Código de Barras:");
        lblCod.setFont(EstiloUI.FUENTE_ETIQUETA);
        txtCodigoManual = new JTextField(14);
        txtCodigoManual.setFont(EstiloUI.FUENTE_CAMPO);

        JButton btnVerificarCodigo = new JButton("Verificar Código");
        btnVerificarCodigo.setFont(EstiloUI.FUENTE_ETIQUETA);

        JLabel lblCant = new JLabel("Cantidad (Unid. o Kg):");
        lblCant.setFont(EstiloUI.FUENTE_ETIQUETA);
        txtCantidadManual = new JTextField("10", 7);
        txtCantidadManual.setFont(EstiloUI.FUENTE_CAMPO);

        JLabel lblNota = new JLabel("Nota / Proveedor:");
        lblNota.setFont(EstiloUI.FUENTE_ETIQUETA);
        txtObservacionManual = new JTextField("Reposición proveedor");
        txtObservacionManual.setFont(EstiloUI.FUENTE_CAMPO);

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.anchor = GridBagConstraints.WEST;

        gbc.gridy = 0;
        gbc.gridx = 0;
        gbc.insets = new Insets(2, 0, 4, 8);
        grillaCamposManual.add(lblCod, gbc);

        gbc.gridx = 1;
        gbc.weightx = 1.0;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(2, 0, 4, 8);
        grillaCamposManual.add(txtCodigoManual, gbc);

        gbc.gridx = 2;
        gbc.weightx = 0.0;
        gbc.fill = GridBagConstraints.NONE;
        gbc.insets = new Insets(2, 0, 4, 14);
        grillaCamposManual.add(btnVerificarCodigo, gbc);

        gbc.gridx = 3;
        gbc.insets = new Insets(2, 0, 4, 8);
        grillaCamposManual.add(lblCant, gbc);

        gbc.gridx = 4;
        gbc.weightx = 0.35;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(2, 0, 4, 0);
        grillaCamposManual.add(txtCantidadManual, gbc);

        gbc.gridy = 1;
        gbc.gridx = 0;
        gbc.weightx = 0.0;
        gbc.fill = GridBagConstraints.NONE;
        gbc.insets = new Insets(2, 0, 2, 8);
        grillaCamposManual.add(lblNota, gbc);

        gbc.gridx = 1;
        gbc.gridwidth = 4;
        gbc.weightx = 1.0;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(2, 0, 2, 0);
        grillaCamposManual.add(txtObservacionManual, gbc);

        JButton btnImpactarManual = EstiloUI.crearBotonGrande(
                "SUMAR STOCK MANUAL",
                "Incrementa unidades o kilos en SQL",
                EstiloUI.COLOR_BOTON_EXITO);
        btnImpactarManual.setPreferredSize(new Dimension(225, 60));

        lblProductoDetectado = new JLabel("Ingrese o escanee un código de barras para sumar unidades o kilos a su stock actual.");
        lblProductoDetectado.setFont(new Font("SansSerif", Font.BOLD, 13));
        lblProductoDetectado.setForeground(EstiloUI.COLOR_ENCABEZADO);

        panelManual.add(grillaCamposManual, BorderLayout.CENTER);
        panelManual.add(btnImpactarManual, BorderLayout.EAST);
        panelManual.add(lblProductoDetectado, BorderLayout.SOUTH);

        btnVerificarCodigo.addActionListener(e -> {
            Producto p = controlador.buscarProductoPorCodigo(txtCodigoManual.getText());
            if (p != null) {
                lblProductoDetectado.setForeground(EstiloUI.COLOR_BOTON_EXITO);
                lblProductoDetectado.setText("Producto encontrado: " + p.getNombre()
                        + " | Stock actual: " + p.getStockFormateado() + " | Precio: $"
                        + String.format("%.2f", Double.valueOf(p.getPrecioUnitario())));
            } else {
                lblProductoDetectado.setForeground(EstiloUI.COLOR_BOTON_PELIGRO);
                lblProductoDetectado.setText("No existe un producto registrado con ese código de barras.");
            }
        });

        btnImpactarManual.addActionListener(e -> {
            try {
                double cant = Double.parseDouble(txtCantidadManual.getText().trim().replace(",", "."));
                String rta = controlador.cargarStockManual(
                        txtCodigoManual.getText(), cant, txtObservacionManual.getText());
                if (rta.startsWith("OK:")) {
                    lblProductoDetectado.setForeground(EstiloUI.COLOR_BOTON_EXITO);
                    lblProductoDetectado.setText(rta);
                    JOptionPane.showMessageDialog(VentanaCargaStock.this, rta,
                            "Stock Actualizado", JOptionPane.INFORMATION_MESSAGE);
                    txtCodigoManual.setText("");
                } else {
                    JOptionPane.showMessageDialog(VentanaCargaStock.this, rta,
                            "Atención", JOptionPane.WARNING_MESSAGE);
                }
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(VentanaCargaStock.this,
                        "Ingrese una cantidad numérica válida mayor a 0 (ej. 10 o 5.5).");
            }
        });

        return panelManual;
    }

    private JPanel construirPanelImportacionMasiva() {
        JPanel panelExcel = new JPanel(new BorderLayout(8, 8));
        panelExcel.setBackground(Color.WHITE);
        panelExcel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder(
                        BorderFactory.createLineBorder(EstiloUI.COLOR_BOTON_EXITO, 2),
                        " OPCIÓN 2: Importación Masiva de Catálogo Inicial y Stock (.xlsx / .csv) "),
                BorderFactory.createEmptyBorder(8, 10, 8, 10)
        ));

        JPanel panelControlesSuperior = new JPanel(new BorderLayout(8, 6));
        panelControlesSuperior.setOpaque(false);

        // Barra de botones principales
        JPanel grupoBtnsExcel = new JPanel(new GridLayout(1, 3, 10, 0));
        grupoBtnsExcel.setOpaque(false);

        JButton btnDescargarPlantilla = EstiloUI.crearBotonGrande(
                "DESCARGAR PLANTILLA",
                "Guarda archivo .csv de ejemplo",
                EstiloUI.COLOR_BOTON_NEUTRO);
        btnDescargarPlantilla.setPreferredSize(new Dimension(215, 54));

        JButton btnSeleccionarExcel = EstiloUI.crearBotonGrande(
                "1. SELECCIONAR PLANILLA",
                "Abre archivo .xlsx o .csv",
                EstiloUI.COLOR_BOTON_PRIMARIO);
        btnSeleccionarExcel.setPreferredSize(new Dimension(220, 54));

        JButton btnConfirmarCargaExcel = EstiloUI.crearBotonGrande(
                "2. CONFIRMAR E IMPORTAR",
                "Impacta lote en transacción ACID",
                EstiloUI.COLOR_BOTON_EXITO);
        btnConfirmarCargaExcel.setPreferredSize(new Dimension(225, 54));

        grupoBtnsExcel.add(btnDescargarPlantilla);
        grupoBtnsExcel.add(btnSeleccionarExcel);
        grupoBtnsExcel.add(btnConfirmarCargaExcel);

        panelControlesSuperior.add(grupoBtnsExcel, BorderLayout.NORTH);

        // Opciones de importación y recargo automático desde precio de compra
        JPanel panelOpciones = new JPanel(new GridBagLayout());
        panelOpciones.setOpaque(false);
        panelOpciones.setBorder(BorderFactory.createEmptyBorder(4, 0, 2, 0));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.anchor = GridBagConstraints.WEST;
        gbc.insets = new Insets(2, 0, 2, 8);

        JLabel lblModo = new JLabel("Modo de importación:");
        lblModo.setFont(EstiloUI.FUENTE_ETIQUETA);
        cmbModoImportacion = new JComboBox<>(ModoImportacionCatalogo.values());
        cmbModoImportacion.setFont(EstiloUI.FUENTE_CAMPO);
        cmbModoImportacion.setSelectedItem(ModoImportacionCatalogo.CREAR_Y_SUMAR_STOCK);

        gbc.gridy = 0;
        gbc.gridx = 0;
        panelOpciones.add(lblModo, gbc);

        gbc.gridx = 1;
        gbc.gridwidth = 4;
        gbc.weightx = 1.0;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        panelOpciones.add(cmbModoImportacion, gbc);

        // Renglón 2: Cálculo automático de precio de venta desde compra + % + redondeo comercial
        chkCalcularVentaDesdeCompra = new JCheckBox("Calcular precio de venta si falta (desde compra):");
        chkCalcularVentaDesdeCompra.setFont(EstiloUI.FUENTE_ETIQUETA);
        chkCalcularVentaDesdeCompra.setOpaque(false);
        chkCalcularVentaDesdeCompra.setSelected(true);

        JLabel lblPct = new JLabel("% Ganancia:");
        lblPct.setFont(EstiloUI.FUENTE_ETIQUETA);
        txtPorcentajeGananciaDefecto = new JTextField("35", 5);
        txtPorcentajeGananciaDefecto.setFont(EstiloUI.FUENTE_CAMPO);

        JLabel lblRedondeo = new JLabel("Redondeo:");
        lblRedondeo.setFont(EstiloUI.FUENTE_ETIQUETA);
        cmbModoRedondeo = new JComboBox<>(ModoRedondeoPrecio.values());
        cmbModoRedondeo.setFont(EstiloUI.FUENTE_CAMPO);
        cmbModoRedondeo.setSelectedItem(controlador.getModoRedondeoDefecto());

        gbc.gridy = 1;
        gbc.gridwidth = 1;
        gbc.weightx = 0.0;
        gbc.fill = GridBagConstraints.NONE;
        gbc.gridx = 0;
        panelOpciones.add(chkCalcularVentaDesdeCompra, gbc);

        gbc.gridx = 1;
        panelOpciones.add(lblPct, gbc);

        gbc.gridx = 2;
        panelOpciones.add(txtPorcentajeGananciaDefecto, gbc);

        gbc.gridx = 3;
        panelOpciones.add(lblRedondeo, gbc);

        gbc.gridx = 4;
        gbc.weightx = 1.0;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        panelOpciones.add(cmbModoRedondeo, gbc);

        JLabel lblFormato = new JLabel(
                "<html><b>Plantilla completa:</b> <code>codigo_barras;nombre;categoria;precio_compra;precio_venta;stock_actual;stock_minimo;es_pesable</code> "
                + "(también compatible con el formato clásico <code>Código;Producto;Cantidad;Precio</code>). "
                + "<i>Si tiene un archivo .xls antiguo, guárdelo desde Excel como .xlsx o .csv.</i></html>");
        lblFormato.setFont(new Font("SansSerif", Font.PLAIN, 12));

        gbc.gridy = 2;
        gbc.gridx = 0;
        gbc.gridwidth = 5;
        gbc.weightx = 1.0;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(4, 0, 2, 0);
        panelOpciones.add(lblFormato, gbc);

        panelControlesSuperior.add(panelOpciones, BorderLayout.CENTER);
        panelExcel.add(panelControlesSuperior, BorderLayout.NORTH);

        // Tabla de vista previa
        String[] colsExcel = new String[] {
            "Fila", "Código", "Producto", "Categoría", "Compra ($)",
            "Venta ($)", "Stock", "Pesable", "Acción / Estado"
        };
        modeloTablaExcel = new DefaultTableModel(colsExcel, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        tablaPreviewExcel = EstiloUI.crearTabla(modeloTablaExcel);
        EstiloUI.configurarTabla(tablaPreviewExcel);
        tablaPreviewExcel.setAutoResizeMode(JTable.AUTO_RESIZE_SUBSEQUENT_COLUMNS);
        if (tablaPreviewExcel.getColumnModel().getColumnCount() >= 9) {
            tablaPreviewExcel.getColumnModel().getColumn(0).setPreferredWidth(46);
            tablaPreviewExcel.getColumnModel().getColumn(1).setPreferredWidth(115);
            tablaPreviewExcel.getColumnModel().getColumn(2).setPreferredWidth(175);
            tablaPreviewExcel.getColumnModel().getColumn(3).setPreferredWidth(95);
            tablaPreviewExcel.getColumnModel().getColumn(4).setPreferredWidth(85);
            tablaPreviewExcel.getColumnModel().getColumn(5).setPreferredWidth(110);
            tablaPreviewExcel.getColumnModel().getColumn(6).setPreferredWidth(65);
            tablaPreviewExcel.getColumnModel().getColumn(7).setPreferredWidth(62);
            tablaPreviewExcel.getColumnModel().getColumn(8).setPreferredWidth(270);
        }
        panelExcel.add(new JScrollPane(tablaPreviewExcel), BorderLayout.CENTER);

        // Barra inferior de resumen en vivo
        JPanel barraResumen = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        barraResumen.setOpaque(false);
        lblResumenImportacion = new JLabel("Sin planilla cargada. Puede descargar la plantilla .csv de ejemplo o abrir su archivo .xlsx / .csv.");
        lblResumenImportacion.setFont(EstiloUI.FUENTE_ETIQUETA);
        barraResumen.add(lblResumenImportacion);
        panelExcel.add(barraResumen, BorderLayout.SOUTH);

        // Eventos
        btnDescargarPlantilla.addActionListener(e -> descargarPlantillaCsv());
        btnSeleccionarExcel.addActionListener(e -> seleccionarYPrevisualizarExcel());
        btnConfirmarCargaExcel.addActionListener(e -> confirmarCargaMasivaExcel());

        cmbModoImportacion.addActionListener(e -> reevaluarPreviewEnVivo());
        cmbModoRedondeo.addActionListener(e -> reevaluarPreviewEnVivo());
        chkCalcularVentaDesdeCompra.addActionListener(e -> {
            actualizarEstadoControlesAutoPrecio();
            reevaluarPreviewEnVivo();
        });
        txtPorcentajeGananciaDefecto.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                reevaluarPreviewEnVivo();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                reevaluarPreviewEnVivo();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                reevaluarPreviewEnVivo();
            }
        });

        actualizarEstadoControlesAutoPrecio();
        return panelExcel;
    }

    public void alMostrarPanel() {
        actualizandoControles = true;
        try {
            cmbModoRedondeo.setSelectedItem(controlador.getModoRedondeoDefecto());
        } finally {
            actualizandoControles = false;
        }
        txtCodigoManual.requestFocusInWindow();
    }

    private void actualizarEstadoControlesAutoPrecio() {
        boolean activo = chkCalcularVentaDesdeCompra.isSelected();
        txtPorcentajeGananciaDefecto.setEnabled(activo);
        cmbModoRedondeo.setEnabled(activo);
    }

    private double leerPorcentajeGananciaDefecto() {
        try {
            String txt = txtPorcentajeGananciaDefecto.getText().trim().replace(",", ".").replace("%", "");
            if (txt.isEmpty()) {
                return -1.0;
            }
            double val = Double.parseDouble(txt);
            return val >= 0.0 ? val : -1.0;
        } catch (NumberFormatException ex) {
            return -1.0;
        }
    }

    private ModoImportacionCatalogo getModoSeleccionado() {
        ModoImportacionCatalogo modo = (ModoImportacionCatalogo) cmbModoImportacion.getSelectedItem();
        return modo != null ? modo : ModoImportacionCatalogo.CREAR_Y_SUMAR_STOCK;
    }

    private ModoRedondeoPrecio getRedondeoSeleccionado() {
        ModoRedondeoPrecio red = (ModoRedondeoPrecio) cmbModoRedondeo.getSelectedItem();
        return red != null ? red : controlador.getModoRedondeoDefecto();
    }

    private void descargarPlantillaCsv() {
        JFileChooser selector = new JFileChooser(new File("."));
        selector.setDialogTitle("Guardar Plantilla de Catálogo Inicial (.csv)");
        selector.setFileFilter(new FileNameExtensionFilter("Planilla CSV para Excel (*.csv)", "csv"));
        selector.setSelectedFile(new File("plantilla_catalogo_almacen.csv"));

        if (selector.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            File destino = selector.getSelectedFile();
            if (!destino.getName().toLowerCase().endsWith(".csv")) {
                destino = new File(destino.getParentFile(), destino.getName() + ".csv");
            }
            try {
                controlador.generarPlantillaCatalogoCsv(destino);
                JOptionPane.showMessageDialog(this,
                        "Plantilla guardada correctamente en:\n" + destino.getAbsolutePath()
                        + "\n\nPuede abrirla con Excel o LibreOffice, completar sus productos y luego importarla aquí.",
                        "Plantilla Generada", JOptionPane.INFORMATION_MESSAGE);
            } catch (IOException ex) {
                JOptionPane.showMessageDialog(this,
                        "No se pudo guardar la plantilla: " + ex.getMessage(),
                        "Error al Guardar Plantilla", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void seleccionarYPrevisualizarExcel() {
        JFileChooser selector = new JFileChooser(new File("."));
        selector.setDialogTitle("Seleccione la Planilla (.xlsx o .csv) con el Catálogo o Stock a Importar");
        selector.setFileFilter(new FileNameExtensionFilter("Planillas Excel y CSV (.xlsx, .csv)", "xlsx", "csv"));

        int opcion = selector.showOpenDialog(this);
        if (opcion == JFileChooser.APPROVE_OPTION) {
            File archivo = selector.getSelectedFile();
            try {
                boolean autoPrecio = chkCalcularVentaDesdeCompra.isSelected();
                double pct = leerPorcentajeGananciaDefecto();
                filasPendientesExcel = controlador.previsualizarImportacionCatalogo(
                        archivo,
                        getModoSeleccionado(),
                        autoPrecio && pct >= 0.0,
                        pct >= 0.0 ? pct : 0.0,
                        getRedondeoSeleccionado());
                nombreArchivoActual = archivo.getName();
                refrescarTablaExcel();
                JOptionPane.showMessageDialog(this,
                        "Se interpretaron " + filasPendientesExcel.size() + " fila(s) desde '" + nombreArchivoActual
                        + "'.\nRevise la vista previa, ajuste el modo o % si lo necesita, y presione '2. CONFIRMAR E IMPORTAR'.",
                        "Planilla Interpretada", JOptionPane.INFORMATION_MESSAGE);
            } catch (IOException ex) {
                JOptionPane.showMessageDialog(this,
                        "No se pudo leer la planilla: " + ex.getMessage(),
                        "Error de Lectura", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void reevaluarPreviewEnVivo() {
        if (actualizandoControles || filasPendientesExcel == null || filasPendientesExcel.isEmpty()) {
            return;
        }
        boolean autoPrecio = chkCalcularVentaDesdeCompra.isSelected();
        double pct = leerPorcentajeGananciaDefecto();
        controlador.evaluarPrevisualizacionImportacion(
                filasPendientesExcel,
                getModoSeleccionado(),
                autoPrecio && pct >= 0.0,
                pct >= 0.0 ? pct : 0.0,
                getRedondeoSeleccionado());
        refrescarTablaExcel();
    }

    private void confirmarCargaMasivaExcel() {
        if (filasPendientesExcel == null || filasPendientesExcel.isEmpty()) {
            JOptionPane.showMessageDialog(this,
                    "Primero seleccione una planilla con el botón '1. SELECCIONAR PLANILLA'.");
            return;
        }

        int nuevos = 0;
        int actualizar = 0;
        int omitidos = 0;
        int errores = 0;
        for (int i = 0; i < filasPendientesExcel.size(); i++) {
            String acc = filasPendientesExcel.get(i).getTipoAccionPreview();
            if (FilaCargaStock.ACCION_NUEVO.equals(acc)) {
                nuevos++;
            } else if (FilaCargaStock.ACCION_ACTUALIZAR.equals(acc)) {
                actualizar++;
            } else if (FilaCargaStock.ACCION_OMITIR.equals(acc)) {
                omitidos++;
            } else if (FilaCargaStock.ACCION_ERROR.equals(acc)) {
                errores++;
            }
        }

        if (nuevos == 0 && actualizar == 0) {
            JOptionPane.showMessageDialog(this,
                    "No hay filas válidas para importar con la configuración actual.\n"
                    + "Omitidos: " + omitidos + " | Con error: " + errores,
                    "Nada para Importar", JOptionPane.WARNING_MESSAGE);
            return;
        }

        ModoImportacionCatalogo modo = getModoSeleccionado();
        String msgConfirm = "¿Confirma aplicar la importación de '" + nombreArchivoActual + "'?\n\n"
                + "• Modo: " + modo.getEtiqueta() + "\n"
                + "• Productos nuevos a crear: " + nuevos + "\n"
                + "• Productos existentes a actualizar: " + actualizar + "\n"
                + "• Filas omitidas: " + omitidos + "\n"
                + "• Filas con error (no se importarán): " + errores + "\n\n"
                + "La operación se ejecutará dentro de una única transacción atómica (ACID).";

        int rta = JOptionPane.showConfirmDialog(this, msgConfirm,
                "Confirmar Importación Masiva", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
        if (rta != JOptionPane.YES_OPTION) {
            return;
        }

        int procesados = controlador.aplicarImportacionCatalogo(filasPendientesExcel, nombreArchivoActual, modo);
        refrescarTablaExcel();
        JOptionPane.showMessageDialog(this,
                "Importación finalizada: se crearon/actualizaron " + procesados + " producto(s) en la base de datos SQL.",
                "Importación Completada", JOptionPane.INFORMATION_MESSAGE);
    }

    private void refrescarTablaExcel() {
        modeloTablaExcel.setRowCount(0);
        int nuevos = 0;
        int actualizar = 0;
        int omitidos = 0;
        int errores = 0;

        for (int i = 0; i < filasPendientesExcel.size(); i++) {
            FilaCargaStock f = filasPendientesExcel.get(i);
            String acc = f.getTipoAccionPreview();
            if (FilaCargaStock.ACCION_NUEVO.equals(acc)) {
                nuevos++;
            } else if (FilaCargaStock.ACCION_ACTUALIZAR.equals(acc)) {
                actualizar++;
            } else if (FilaCargaStock.ACCION_OMITIR.equals(acc)) {
                omitidos++;
            } else if (FilaCargaStock.ACCION_ERROR.equals(acc)) {
                errores++;
            }

            String compraTxt = f.getPrecioCompra() > 0
                    ? String.format("$ %.2f", Double.valueOf(f.getPrecioCompra()))
                    : "-";
            double ventaEf = f.getPrecioVentaEfectivo();
            String ventaTxt;
            if (ventaEf > 0) {
                ventaTxt = String.format("$ %.2f%s",
                        Double.valueOf(ventaEf),
                        f.isPrecioCalculadoAutomaticamente() ? " (auto)" : "");
            } else {
                ventaTxt = "(Sin cambio)";
            }

            String pesableTxt;
            if (f.getEsPesableExplicito() != null) {
                pesableTxt = f.getEsPesableExplicito().booleanValue() ? "SI (Kg)" : "NO";
            } else {
                pesableTxt = "Auto";
            }

            modeloTablaExcel.addRow(new Object[] {
                Integer.valueOf(f.getNumeroFila()),
                f.getCodigoBarras(),
                f.getNombreProducto(),
                f.getCategoria(),
                compraTxt,
                ventaTxt,
                Double.valueOf(f.getCantidadASumar()),
                pesableTxt,
                f.getEstadoValidacion()
            });
        }

        if (filasPendientesExcel.isEmpty()) {
            lblResumenImportacion.setText("Sin planilla cargada. Puede descargar la plantilla .csv de ejemplo o abrir su archivo .xlsx / .csv.");
        } else {
            lblResumenImportacion.setText(String.format(
                    "Archivo: %s  |  Total filas: %d  |  Nuevos: %d  |  A actualizar: %d  |  Omitidos: %d  |  Con error: %d",
                    nombreArchivoActual,
                    Integer.valueOf(filasPendientesExcel.size()),
                    Integer.valueOf(nuevos),
                    Integer.valueOf(actualizar),
                    Integer.valueOf(omitidos),
                    Integer.valueOf(errores)));
        }
    }
}
