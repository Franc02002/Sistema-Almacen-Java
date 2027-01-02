package almacen.vista;

import almacen.controlador.ControladorAlmacen;
import almacen.modelo.Producto;
import almacen.util.FilaCargaStock;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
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
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;

/**
 * Vista para "Cargar Stock de Productos Existentes" (Manual o Planilla Excel)
 * adaptada con layouts elásticos de múltiples filas para notebooks de 14 pulgadas.
 */
public class VentanaCargaStock extends JPanel {

    private final ControladorAlmacen controlador;
    private final VentanaMenuPrincipal navegador;
    private JTextField txtCodigoManual;
    private JTextField txtCantidadManual;
    private JTextField txtObservacionManual;
    private JLabel lblProductoDetectado;
    private JTable tablaPreviewExcel;
    private DefaultTableModel modeloTablaExcel;
    private List<FilaCargaStock> filasPendientesExcel;
    private String nombreArchivoActual;

    public VentanaCargaStock(ControladorAlmacen controlador, VentanaMenuPrincipal navegador) {
        this.controlador = controlador;
        this.navegador = navegador;
        this.filasPendientesExcel = new ArrayList<>();
        this.nombreArchivoActual = "";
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
                "CARGA DE STOCK",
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

        // 1. SECCIÓN SUPERIOR: Carga Manual en 2 filas a la izquierda + Botón de impacto a la derecha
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

        // Fila 0: Código + Verificar + Cantidad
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

        // Fila 1: Nota elástica de punta a punta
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
        btnImpactarManual.setPreferredSize(new Dimension(225, 62));

        lblProductoDetectado = new JLabel("Ingrese o escanee un código de barras para sumar unidades o kilos a su stock actual.");
        lblProductoDetectado.setFont(new Font("SansSerif", Font.BOLD, 14));
        lblProductoDetectado.setForeground(EstiloUI.COLOR_ENCABEZADO);

        panelManual.add(grillaCamposManual, BorderLayout.CENTER);
        panelManual.add(btnImpactarManual, BorderLayout.EAST);
        panelManual.add(lblProductoDetectado, BorderLayout.SOUTH);

        panelCuerpo.add(panelManual, BorderLayout.NORTH);

        // 2. SECCIÓN CENTRAL E INFERIOR: Carga Masiva interpretando Planilla Excel (.xlsx / .csv)
        JPanel panelExcel = new JPanel(new BorderLayout(8, 8));
        panelExcel.setBackground(Color.WHITE);
        panelExcel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder(
                        BorderFactory.createLineBorder(EstiloUI.COLOR_BOTON_EXITO, 2),
                        " OPCIÓN 2: Carga Masiva de Stock Interpretando Planilla Excel (.xlsx / .csv) "),
                BorderFactory.createEmptyBorder(8, 10, 8, 10)
        ));

        JPanel barraBotonesExcel = new JPanel(new BorderLayout(14, 6));
        barraBotonesExcel.setOpaque(false);

        JPanel grupoBtnsExcel = new JPanel(new GridLayout(1, 2, 10, 0));
        grupoBtnsExcel.setOpaque(false);

        JButton btnSeleccionarExcel = EstiloUI.crearBotonGrande(
                "1. SELECCIONAR EXCEL",
                "Abre archivo .xlsx o .csv",
                EstiloUI.COLOR_BOTON_PRIMARIO);
        btnSeleccionarExcel.setPreferredSize(new Dimension(225, 58));

        JButton btnConfirmarCargaExcel = EstiloUI.crearBotonGrande(
                "2. CONFIRMAR Y CARGAR",
                "Impacta filas en inventario",
                EstiloUI.COLOR_BOTON_EXITO);
        btnConfirmarCargaExcel.setPreferredSize(new Dimension(225, 58));

        grupoBtnsExcel.add(btnSeleccionarExcel);
        grupoBtnsExcel.add(btnConfirmarCargaExcel);

        JLabel lblFormato = new JLabel(
                "<html><b>Formato esperado de la planilla Excel:</b><br>"
                + "Columna A: <code>Código de Barras</code> | Columna B: <code>Nombre</code> (opc.) | "
                + "Columna C (o B): <code>Cantidad a Sumar</code> | Columna D: <code>Precio</code> (opc.)</html>");

        barraBotonesExcel.add(grupoBtnsExcel, BorderLayout.WEST);
        barraBotonesExcel.add(lblFormato, BorderLayout.CENTER);

        panelExcel.add(barraBotonesExcel, BorderLayout.NORTH);

        String[] colsExcel = new String[] {
            "Fila Excel", "Código de Barras", "Producto en Almacén",
            "Cantidad a Sumar", "Precio Opcional ($)", "Estado de Interpretación"
        };
        modeloTablaExcel = new DefaultTableModel(colsExcel, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        tablaPreviewExcel = EstiloUI.crearTabla(modeloTablaExcel);
        EstiloUI.configurarTabla(tablaPreviewExcel);
        panelExcel.add(new JScrollPane(tablaPreviewExcel), BorderLayout.CENTER);

        panelCuerpo.add(panelExcel, BorderLayout.CENTER);
        add(panelCuerpo, BorderLayout.CENTER);

        // Eventos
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

        btnSeleccionarExcel.addActionListener(e -> seleccionarYPrevisualizarExcel());
        btnConfirmarCargaExcel.addActionListener(e -> confirmarCargaMasivaExcel());
    }

    public void alMostrarPanel() {
        txtCodigoManual.requestFocusInWindow();
    }

    private void seleccionarYPrevisualizarExcel() {
        JFileChooser selector = new JFileChooser(new File("."));
        selector.setDialogTitle("Seleccione la Planilla Excel (.xlsx o .csv) con el Stock a Cargar");
        selector.setFileFilter(new FileNameExtensionFilter("Planillas Excel (.xlsx, .csv)", "xlsx", "csv"));

        int opcion = selector.showOpenDialog(this);
        if (opcion == JFileChooser.APPROVE_OPTION) {
            File archivo = selector.getSelectedFile();
            try {
                filasPendientesExcel = controlador.previsualizarPlanillaExcel(archivo);
                nombreArchivoActual = archivo.getName();
                refrescarTablaExcel();
                JOptionPane.showMessageDialog(this,
                        "Se interpretaron " + filasPendientesExcel.size() + " filas desde '" + nombreArchivoActual
                        + "'.\nVerifique la tabla y presione '2. CONFIRMAR Y CARGAR'.",
                        "Planilla Excel Interpretada", JOptionPane.INFORMATION_MESSAGE);
            } catch (IOException ex) {
                JOptionPane.showMessageDialog(this,
                        "No se pudo leer la planilla: " + ex.getMessage(),
                        "Error de Lectura Excel", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void confirmarCargaMasivaExcel() {
        if (filasPendientesExcel == null || filasPendientesExcel.isEmpty()) {
            JOptionPane.showMessageDialog(this,
                    "Primero seleccione una planilla Excel con el botón '1. SELECCIONAR EXCEL'.");
            return;
        }
        int actualizados = controlador.aplicarCargaDesdeExcel(filasPendientesExcel, nombreArchivoActual);
        refrescarTablaExcel();
        JOptionPane.showMessageDialog(this,
                "Proceso finalizado: Se actualizaron/cargaron " + actualizados + " productos en la base de datos SQL.",
                "Carga Masiva Completada", JOptionPane.INFORMATION_MESSAGE);
    }

    private void refrescarTablaExcel() {
        modeloTablaExcel.setRowCount(0);
        for (int i = 0; i < filasPendientesExcel.size(); i++) {
            FilaCargaStock f = filasPendientesExcel.get(i);
            modeloTablaExcel.addRow(new Object[] {
                Integer.valueOf(f.getNumeroFila()),
                f.getCodigoBarras(),
                f.getNombreProducto(),
                Double.valueOf(f.getCantidadASumar()),
                f.getNuevoPrecioOpcional() > 0 ? String.format("$ %.2f", Double.valueOf(f.getNuevoPrecioOpcional())) : "(Sin cambio)",
                f.getEstadoValidacion()
            });
        }
    }
}
