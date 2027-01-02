package almacen.vista;

import almacen.controlador.ControladorAlmacen;
import almacen.modelo.ModoAjustePrecio;
import almacen.modelo.ModoRedondeoPrecio;
import almacen.modelo.Producto;
import almacen.modelo.VistaPreviaAjustePrecio;
import almacen.util.MonedaUtil;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Window;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

/**
 * Vista para "Subir y Gestionar Productos del Almacén" integrada en el CardLayout
 * y optimizada para pantallas de notebooks de 14 pulgadas o superiores:
 * - Formulario lateral compacto con GridBagLayout elástico.
 * - Buscador superior con campo central flexible que nunca queda tapado por botones.
 * - Modal de modificación masiva de precios con filas apiladas explícitas para que
 *   los campos de entrada de Monto ($) y Porcentaje (%) sean 100% visibles sin agrandar la ventana.
 */
public class VentanaGestionProductos extends JPanel {

    public static final String[] CATEGORIAS_PERMITIDAS = new String[] {
        "Almacén", "Carnicería", "Fiambres", "Verdura/Fruta", "Panes", "Heladera",
        "Lácteos", "Galletitas", "Jugos", "Cervezas", "Gaseosas", "otras Bebidas",
        "Limpieza", "Snacks", "Higiene", "Golosinas"
    };

    private final ControladorAlmacen controlador;
    private final VentanaMenuPrincipal navegador;
    private JLabel lblModoFormulario;
    private JTextField txtCodigoBarras;
    private JTextField txtNombre;
    private JComboBox<String> cmbCategoria;
    private JCheckBox chkEsPesable;
    private JLabel lblPrecioDinamico;
    private JLabel lblStockDinamico;
    private JTextField txtPrecioCosto;
    private JLabel lblMargenVivo;
    private JTextField txtPrecio;
    private JTextField txtStockInicial;
    private JTextField txtStockMinimo;
    private JTextField txtBuscarNombre;
    private JTable tablaProductos;
    private DefaultTableModel modeloTabla;
    private List<Producto> listaProductosCache;
    private List<Producto> listaProductosVisibles;
    private String codigoEnEdicion;
    private JButton btnEliminarProducto;
    private JPanel panelRecalculoIndividual;
    private JLabel lblRecalculoIndividual;
    private JComboBox<ModoRedondeoPrecio> cmbRedondeoIndividual;
    private BigDecimal porcentajeObjetivoEditando = null;
    private boolean actualizandoPrecioAutomaticamente = false;

    public VentanaGestionProductos(ControladorAlmacen controlador, VentanaMenuPrincipal navegador) {
        this.controlador = controlador;
        this.navegador = navegador;
        this.listaProductosCache = new ArrayList<>();
        this.listaProductosVisibles = new ArrayList<>();
        this.codigoEnEdicion = null;
        configurarPanel();
        inicializarComponentes();
        cargarTablaCatalogo();
    }

    private void configurarPanel() {
        setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        setLayout(new BorderLayout(8, 8));
    }

    private void inicializarComponentes() {
        JPanel panelNorte = new JPanel(new BorderLayout());
        panelNorte.setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        panelNorte.setBorder(BorderFactory.createEmptyBorder(8, 12, 2, 12));

        JButton btnRefrescar = new JButton("Actualizar Catálogo");
        btnRefrescar.setFont(EstiloUI.FUENTE_ETIQUETA);

        JPanel banner = EstiloUI.crearBarraEncabezadoSeccion(
                "ALTA Y GESTIÓN DE PRODUCTOS",
                e -> {
                    if (navegador != null) {
                        navegador.volverAtras();
                    }
                },
                btnRefrescar);
        panelNorte.add(banner, BorderLayout.CENTER);
        add(panelNorte, BorderLayout.NORTH);

        // Panel Izquierdo: Indicador de Modo + Formulario compacto + Botones
        JPanel contenedorIzquierdo = new JPanel(new BorderLayout(6, 6));
        contenedorIzquierdo.setBackground(Color.WHITE);
        contenedorIzquierdo.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createEmptyBorder(2, 12, 12, 4),
                BorderFactory.createTitledBorder(
                        BorderFactory.createLineBorder(EstiloUI.COLOR_BOTON_PRIMARIO, 2),
                        " Datos del Producto ")));

        lblModoFormulario = new JLabel("MODO: ALTA DE NUEVO PRODUCTO", SwingConstants.CENTER);
        lblModoFormulario.setOpaque(true);
        lblModoFormulario.setBackground(EstiloUI.colorSuperficieExito());
        lblModoFormulario.setForeground(EstiloUI.colorTextoExito());
        lblModoFormulario.setFont(new Font("SansSerif", Font.BOLD, 12));
        lblModoFormulario.setBorder(BorderFactory.createEmptyBorder(5, 6, 5, 6));
        contenedorIzquierdo.add(lblModoFormulario, BorderLayout.NORTH);

        JPanel panelFormulario = new JPanel(new GridBagLayout());
        panelFormulario.setBackground(Color.WHITE);
        panelFormulario.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));

        txtCodigoBarras = new JTextField(13);
        txtCodigoBarras.setFont(EstiloUI.FUENTE_CAMPO);
        txtNombre = new JTextField(13);
        txtNombre.setFont(EstiloUI.FUENTE_CAMPO);
        cmbCategoria = new JComboBox<>(CATEGORIAS_PERMITIDAS);
        cmbCategoria.setEditable(false);
        cmbCategoria.setFont(EstiloUI.FUENTE_CAMPO);

        chkEsPesable = new JCheckBox("Vender por peso ($/Kg)");
        chkEsPesable.setFont(EstiloUI.FUENTE_ETIQUETA);
        chkEsPesable.setOpaque(false);
        chkEsPesable.setToolTipText("Marque si se vende fraccionado ingresando monto en pesos");

        lblPrecioDinamico = new JLabel("Precio Venta ($ c/u):");
        lblPrecioDinamico.setFont(EstiloUI.FUENTE_ETIQUETA);

        lblStockDinamico = new JLabel("Stock Actual (Unid.):");
        lblStockDinamico.setFont(EstiloUI.FUENTE_ETIQUETA);

        txtPrecioCosto = new JTextField("0.00", 10);
        txtPrecioCosto.setFont(EstiloUI.FUENTE_CAMPO);
        txtPrecioCosto.setToolTipText("Precio de compra al proveedor (el porcentaje de ganancia se calcula automáticamente)");

        lblMargenVivo = new JLabel("— (se calcula al ingresar compra y venta)");
        lblMargenVivo.setFont(new Font("SansSerif", Font.BOLD, 13));
        lblMargenVivo.setForeground(EstiloUI.colorTextoSecundario());

        txtPrecio = new JTextField("0.00", 10);
        txtPrecio.setFont(EstiloUI.FUENTE_CAMPO);
        txtStockInicial = new JTextField("0", 10);
        txtStockInicial.setFont(EstiloUI.FUENTE_CAMPO);
        txtStockMinimo = new JTextField("5", 10);
        txtStockMinimo.setFont(EstiloUI.FUENTE_CAMPO);

        lblRecalculoIndividual = crearEtiqueta("Ajuste por costo:");
        cmbRedondeoIndividual = new JComboBox<>(ModoRedondeoPrecio.values());
        cmbRedondeoIndividual.setFont(new Font("SansSerif", Font.PLAIN, 12));
        cmbRedondeoIndividual.setSelectedItem(controlador.getModoRedondeoDefecto());
        JButton btnRecalcularVentaIndiv = new JButton("Recalcular Venta");
        btnRecalcularVentaIndiv.setFont(new Font("SansSerif", Font.BOLD, 12));
        btnRecalcularVentaIndiv.setBackground(EstiloUI.COLOR_BOTON_PRIMARIO);
        btnRecalcularVentaIndiv.setForeground(Color.WHITE);
        btnRecalcularVentaIndiv.setFocusPainted(false);
        btnRecalcularVentaIndiv.setToolTipText("Recalcula el precio de venta usando el % objetivo y redondeo escalonado comercial");

        panelRecalculoIndividual = new JPanel(new BorderLayout(4, 0));
        panelRecalculoIndividual.setOpaque(false);
        panelRecalculoIndividual.add(cmbRedondeoIndividual, BorderLayout.CENTER);
        panelRecalculoIndividual.add(btnRecalcularVentaIndiv, BorderLayout.EAST);
        lblRecalculoIndividual.setVisible(false);
        panelRecalculoIndividual.setVisible(false);

        agregarFilaFormulario(panelFormulario, 0, crearEtiqueta("Código de Barras:"), txtCodigoBarras);
        agregarFilaFormulario(panelFormulario, 1, crearEtiqueta("Nombre Producto:"), txtNombre);
        agregarFilaFormulario(panelFormulario, 2, crearEtiqueta("Rubro / Categoría:"), cmbCategoria);
        agregarFilaFormulario(panelFormulario, 3, crearEtiqueta("Modalidad Venta:"), chkEsPesable);
        agregarFilaFormulario(panelFormulario, 4, crearEtiqueta("Precio Compra ($):"), txtPrecioCosto);
        agregarFilaFormulario(panelFormulario, 5, lblPrecioDinamico, txtPrecio);
        agregarFilaFormulario(panelFormulario, 6, crearEtiqueta("Ganancia / Margen:"), lblMargenVivo);
        agregarFilaFormulario(panelFormulario, 7, lblRecalculoIndividual, panelRecalculoIndividual);
        agregarFilaFormulario(panelFormulario, 8, lblStockDinamico, txtStockInicial);
        agregarFilaFormulario(panelFormulario, 9, crearEtiqueta("Stock Mín. Alerta:"), txtStockMinimo);

        contenedorIzquierdo.add(panelFormulario, BorderLayout.CENTER);

        JPanel panelBotonesForm = new JPanel(new BorderLayout(0, 6));
        panelBotonesForm.setBackground(Color.WHITE);
        panelBotonesForm.setBorder(BorderFactory.createEmptyBorder(2, 8, 6, 8));

        JButton btnGuardar = EstiloUI.crearBotonGrande(
                "GUARDAR PRODUCTO",
                "Valida duplicados y guarda en SQL",
                EstiloUI.COLOR_BOTON_EXITO);
        btnGuardar.setPreferredSize(new Dimension(250, 56));

        JPanel filaSecundariaForm = new JPanel(new GridLayout(1, 2, 6, 0));
        filaSecundariaForm.setOpaque(false);

        JButton btnDuplicarVariante = new JButton("Duplicar Variante");
        btnDuplicarVariante.setFont(new Font("SansSerif", Font.BOLD, 12));
        btnDuplicarVariante.setBackground(EstiloUI.COLOR_BOTON_PRIMARIO);
        btnDuplicarVariante.setForeground(Color.WHITE);
        btnDuplicarVariante.setFocusPainted(false);
        btnDuplicarVariante.setToolTipText("Copia rubro y precio para cargar otro sabor/variante con nuevo código sin pisar el actual");

        JButton btnLimpiar = new JButton("Nuevo / Limpiar");
        btnLimpiar.setFont(new Font("SansSerif", Font.BOLD, 12));
        btnLimpiar.setBackground(EstiloUI.COLOR_BOTON_NEUTRO);
        btnLimpiar.setForeground(Color.WHITE);
        btnLimpiar.setFocusPainted(false);

        filaSecundariaForm.add(btnDuplicarVariante);
        filaSecundariaForm.add(btnLimpiar);

        btnEliminarProducto = new JButton("ELIMINAR PRODUCTO SELECCIONADO");
        btnEliminarProducto.setFont(new Font("SansSerif", Font.BOLD, 12));
        btnEliminarProducto.setBackground(EstiloUI.COLOR_BOTON_PELIGRO);
        btnEliminarProducto.setForeground(Color.WHITE);
        btnEliminarProducto.setFocusPainted(false);
        btnEliminarProducto.setEnabled(false);
        btnEliminarProducto.setToolTipText("Baja controlada del producto seleccionado (solo ADMIN / ENCARGADO, con confirmación robusta)");

        JPanel bloqueSecundario = new JPanel(new GridLayout(2, 1, 0, 6));
        bloqueSecundario.setOpaque(false);
        bloqueSecundario.add(filaSecundariaForm);
        bloqueSecundario.add(btnEliminarProducto);

        panelBotonesForm.add(btnGuardar, BorderLayout.NORTH);
        panelBotonesForm.add(bloqueSecundario, BorderLayout.SOUTH);
        contenedorIzquierdo.add(panelBotonesForm, BorderLayout.SOUTH);

        contenedorIzquierdo.setPreferredSize(new Dimension(355, 520));
        add(contenedorIzquierdo, BorderLayout.WEST);

        // Panel Central: Buscador elástico + Botón de Ajuste Masivo + Tabla
        JPanel panelTabla = new JPanel(new BorderLayout(8, 8));
        panelTabla.setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        panelTabla.setBorder(BorderFactory.createEmptyBorder(2, 4, 12, 12));

        JPanel panelHerramientas = new JPanel(new BorderLayout(10, 4));
        panelHerramientas.setBackground(Color.WHITE);
        panelHerramientas.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(190, 205, 225), 2),
                BorderFactory.createEmptyBorder(8, 12, 8, 12)));

        JLabel lblBuscar = new JLabel("Buscar producto / línea:");
        lblBuscar.setFont(EstiloUI.FUENTE_ETIQUETA);
        lblBuscar.setForeground(EstiloUI.COLOR_ENCABEZADO);

        txtBuscarNombre = new JTextField();
        txtBuscarNombre.setFont(EstiloUI.FUENTE_CAMPO);
        txtBuscarNombre.setToolTipText("Ej: escriba 'Manaos 3L' para filtrar sabores y luego toque 'MODIFICAR PRECIOS'");

        JButton btnModificarPrecios = EstiloUI.crearBotonGrande(
                "MODIFICAR PRECIOS",
                "Monto fijo (+$/=$) o Categoría (%)",
                EstiloUI.COLOR_BOTON_ADVERTENCIA);
        btnModificarPrecios.setPreferredSize(new Dimension(245, 54));

        panelHerramientas.add(lblBuscar, BorderLayout.WEST);
        panelHerramientas.add(txtBuscarNombre, BorderLayout.CENTER);
        panelHerramientas.add(btnModificarPrecios, BorderLayout.EAST);
        panelTabla.add(panelHerramientas, BorderLayout.NORTH);

        String[] cols = new String[] {
            "Código", "Nombre del Producto", "Categoría",
            "Costo ($)", "Precio ($)", "Margen", "Modalidad", "Stock Actual", "Estado Stock"
        };
        modeloTabla = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        tablaProductos = EstiloUI.crearTabla(modeloTabla);
        EstiloUI.configurarTabla(tablaProductos);
        tablaProductos.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        tablaProductos.getColumnModel().getColumn(0).setPreferredWidth(100);
        tablaProductos.getColumnModel().getColumn(1).setPreferredWidth(210);
        configurarRenderizadorEstadoStock();

        JScrollPane scroll = new JScrollPane(tablaProductos);
        scroll.setBorder(BorderFactory.createTitledBorder(
                " Catálogo Actual (Puede seleccionar varios productos con Ctrl/Shift para ajustarles el precio juntos) "));
        panelTabla.add(scroll, BorderLayout.CENTER);

        add(panelTabla, BorderLayout.CENTER);

        // Eventos
        Runnable actualizarEtiquetasModalidad = () -> {
            if (chkEsPesable.isSelected()) {
                lblPrecioDinamico.setText("Precio x 1 Kg ($/Kg):");
                lblPrecioDinamico.setForeground(EstiloUI.colorTextoInfo());
                lblStockDinamico.setText("Stock Actual (Kg):");
            } else {
                lblPrecioDinamico.setText("Precio Venta ($ c/u):");
                lblPrecioDinamico.setForeground(EstiloUI.colorTextoPrincipal());
                lblStockDinamico.setText("Stock Actual (Unid.):");
            }
        };

        chkEsPesable.addActionListener(e -> actualizarEtiquetasModalidad.run());

        cmbCategoria.addActionListener(e -> {
            if (codigoEnEdicion == null) {
                Object item = cmbCategoria.getSelectedItem();
                String cat = item != null ? item.toString() : "Almacén";
                chkEsPesable.setSelected(Producto.inferirPesablePorCategoria(cat));
                actualizarEtiquetasModalidad.run();
            }
        });

        txtBuscarNombre.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { aplicarFiltroBusqueda(); }
            @Override public void removeUpdate(DocumentEvent e) { aplicarFiltroBusqueda(); }
            @Override public void changedUpdate(DocumentEvent e) { aplicarFiltroBusqueda(); }
        });

        btnModificarPrecios.addActionListener(e -> mostrarDialogoModificarPrecios());

        tablaProductos.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int fila = tablaProductos.getSelectedRow();
                if (fila >= 0 && fila < listaProductosVisibles.size()) {
                    Producto p = controlador.buscarProductoPorCodigo(listaProductosVisibles.get(fila).getCodigoBarras());
                    if (p != null) {
                        cargarProductoEnFormularioParaEdicion(p, actualizarEtiquetasModalidad);
                    }
                }
            }
        });

        btnGuardar.addActionListener(e -> guardarProductoActual());
        btnDuplicarVariante.addActionListener(e -> prepararDuplicadoControladoComoVariante());
        btnLimpiar.addActionListener(e -> limpiarFormulario());
        btnEliminarProducto.addActionListener(e -> abrirDialogoEliminarProductoRobusto());
        btnRefrescar.addActionListener(e -> cargarTablaCatalogo());

        btnRecalcularVentaIndiv.addActionListener(e -> recalcularVentaIndividualConRedondeo());

        DocumentListener dlCosto = new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { actualizarEtiquetaMargenEnVivo(); }
            @Override public void removeUpdate(DocumentEvent e) { actualizarEtiquetaMargenEnVivo(); }
            @Override public void changedUpdate(DocumentEvent e) { actualizarEtiquetaMargenEnVivo(); }
        };
        DocumentListener dlVenta = new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) {
                if (!actualizandoPrecioAutomaticamente) {
                    porcentajeObjetivoEditando = null;
                }
                actualizarEtiquetaMargenEnVivo();
            }
            @Override public void removeUpdate(DocumentEvent e) {
                if (!actualizandoPrecioAutomaticamente) {
                    porcentajeObjetivoEditando = null;
                }
                actualizarEtiquetaMargenEnVivo();
            }
            @Override public void changedUpdate(DocumentEvent e) {
                if (!actualizandoPrecioAutomaticamente) {
                    porcentajeObjetivoEditando = null;
                }
                actualizarEtiquetaMargenEnVivo();
            }
        };
        txtPrecioCosto.getDocument().addDocumentListener(dlCosto);
        txtPrecio.getDocument().addDocumentListener(dlVenta);
    }

    private JLabel crearEtiqueta(String texto) {
        JLabel lbl = new JLabel(texto);
        lbl.setFont(EstiloUI.FUENTE_ETIQUETA);
        return lbl;
    }

    private void agregarFilaFormulario(JPanel panel, int fila, JLabel etiqueta, JComponent campo) {
        GridBagConstraints gbcLbl = new GridBagConstraints();
        gbcLbl.gridx = 0;
        gbcLbl.gridy = fila;
        gbcLbl.anchor = GridBagConstraints.WEST;
        gbcLbl.insets = new Insets(4, 2, 4, 8);
        panel.add(etiqueta, gbcLbl);

        GridBagConstraints gbcCampo = new GridBagConstraints();
        gbcCampo.gridx = 1;
        gbcCampo.gridy = fila;
        gbcCampo.weightx = 1.0;
        gbcCampo.fill = GridBagConstraints.HORIZONTAL;
        gbcCampo.insets = new Insets(4, 0, 4, 2);
        panel.add(campo, gbcCampo);
    }

    private void configurarRenderizadorEstadoStock() {
        tablaProductos.getColumnModel().getColumn(8).setCellRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable table, Object value,
                    boolean isSelected, boolean hasFocus, int row, int column) {
                JLabel lbl = (JLabel) super.getTableCellRendererComponent(
                        table, value, isSelected, hasFocus, row, column);
                lbl.setHorizontalAlignment(SwingConstants.CENTER);
                String estado = value != null ? value.toString() : "";
                if ("REPONER STOCK".equalsIgnoreCase(estado)) {
                    lbl.setFont(new Font("SansSerif", Font.BOLD, 13));
                    if (!isSelected) {
                        lbl.setBackground(EstiloUI.colorSuperficiePeligro());
                        lbl.setForeground(EstiloUI.colorTextoPeligro());
                    }
                } else {
                    lbl.setFont(new Font("SansSerif", Font.BOLD, 13));
                    if (!isSelected) {
                        lbl.setBackground(EstiloUI.colorTablaFondo());
                        lbl.setForeground(EstiloUI.colorTextoExito());
                    }
                }
                return lbl;
            }
        });
    }

    private void cargarProductoEnFormularioParaEdicion(Producto p, Runnable actualizarEtiquetasModalidad) {
        this.codigoEnEdicion = p.getCodigoBarras();
        lblModoFormulario.setText("MODO: EDITANDO [" + p.getCodigoBarras() + "]");
        lblModoFormulario.setBackground(EstiloUI.colorSuperficieInfo());
        lblModoFormulario.setForeground(EstiloUI.colorTextoInfo());

        txtCodigoBarras.setText(p.getCodigoBarras());
        txtNombre.setText(p.getNombre());
        seleccionarCategoriaEnCombo(p.getCategoria());
        chkEsPesable.setSelected(p.esProductoPesable());
        actualizarEtiquetasModalidad.run();
        actualizandoPrecioAutomaticamente = true;
        try {
            txtPrecioCosto.setText(String.format("%.2f", Double.valueOf(p.getPrecioCosto())).replace(",", "."));
            txtPrecio.setText(String.format("%.2f", Double.valueOf(p.getPrecioUnitario())).replace(",", "."));
            porcentajeObjetivoEditando = p.tienePrecioCosto() ? p.getPorcentajeGananciaObjetivoDecimal() : null;
        } finally {
            actualizandoPrecioAutomaticamente = false;
        }
        boolean mostrarRecalculo = p.tienePrecioCosto();
        if (lblRecalculoIndividual != null && panelRecalculoIndividual != null) {
            lblRecalculoIndividual.setVisible(mostrarRecalculo);
            panelRecalculoIndividual.setVisible(mostrarRecalculo);
            cmbRedondeoIndividual.setSelectedItem(controlador.getModoRedondeoDefecto());
        }
        actualizarEtiquetaMargenEnVivo();
        txtStockInicial.setText(p.esProductoPesable()
                ? String.format("%.3f", Double.valueOf(p.getStockActual())).replace(",", ".")
                : String.valueOf((int) Math.round(p.getStockActual())));
        txtStockMinimo.setText(p.esProductoPesable()
                ? String.format("%.3f", Double.valueOf(p.getStockMinimo())).replace(",", ".")
                : String.valueOf((int) Math.round(p.getStockMinimo())));
        actualizarEstadoBotonEliminar();
    }

    private void actualizarEstadoBotonEliminar() {
        if (btnEliminarProducto != null) {
            boolean habilitado = codigoEnEdicion != null
                    && !codigoEnEdicion.trim().isEmpty()
                    && controlador.puedeGestionarProductosActual();
            btnEliminarProducto.setEnabled(habilitado);
        }
    }

    /**
     * Diálogo modal de eliminación robusta (solo ADMIN o ENCARGADO):
     * muestra la ficha completa del producto, advierte si posee stock activo,
     * exige motivo obligatorio y obliga a escribir "ELIMINAR" o el código de barras
     * para habilitar la confirmación final.
     */
    private void abrirDialogoEliminarProductoRobusto() {
        if (!controlador.puedeGestionarProductosActual()) {
            JOptionPane.showMessageDialog(this,
                    "Solo los usuarios con rol ADMIN o ENCARGADO pueden eliminar productos.",
                    "Permiso Insuficiente", JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (codigoEnEdicion == null || codigoEnEdicion.trim().isEmpty()) {
            JOptionPane.showMessageDialog(this,
                    "Seleccione primero en la tabla el producto que desea eliminar.",
                    "Ningún Producto Seleccionado", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        Producto prod = controlador.buscarProductoPorCodigo(codigoEnEdicion);
        if (prod == null) {
            JOptionPane.showMessageDialog(this, "El producto seleccionado ya no se encuentra activo.");
            limpiarFormulario();
            cargarTablaCatalogo();
            return;
        }

        Window ventanaPadre = SwingUtilities.getWindowAncestor(this);
        final JDialog dlg = new JDialog(
                ventanaPadre,
                "Confirmación Robusta — Eliminar Producto",
                JDialog.ModalityType.APPLICATION_MODAL);
        dlg.setLayout(new BorderLayout(10, 10));
        dlg.getContentPane().setBackground(EstiloUI.colorFondoVentana());

        JPanel panelNorte = new JPanel(new GridLayout(2, 1, 2, 2));
        panelNorte.setBackground(EstiloUI.COLOR_BOTON_PELIGRO);
        panelNorte.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));
        JLabel lblTit = new JLabel("ELIMINAR PRODUCTO DEL CATÁLOGO", SwingConstants.CENTER);
        lblTit.setFont(new Font("SansSerif", Font.BOLD, 17));
        lblTit.setForeground(Color.WHITE);
        JLabel lblSub = new JLabel("Baja segura: quita el artículo de ventas pero conserva tickets e historial",
                SwingConstants.CENTER);
        lblSub.setFont(new Font("SansSerif", Font.PLAIN, 12));
        lblSub.setForeground(new Color(255, 235, 238));
        panelNorte.add(lblTit);
        panelNorte.add(lblSub);
        dlg.add(panelNorte, BorderLayout.NORTH);

        JPanel panelCentro = new JPanel(new GridBagLayout());
        panelCentro.setBackground(EstiloUI.colorSuperficie());
        panelCentro.setBorder(BorderFactory.createEmptyBorder(12, 18, 12, 18));

        GridBagConstraints g = new GridBagConstraints();
        g.gridx = 0;
        g.weightx = 1.0;
        g.fill = GridBagConstraints.HORIZONTAL;
        g.insets = new Insets(4, 2, 4, 2);

        JPanel ficha = new JPanel(new GridLayout(0, 1, 2, 2));
        ficha.setBackground(EstiloUI.colorSuperficieSuave());
        ficha.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(EstiloUI.COLOR_BOTON_PELIGRO, 1),
                BorderFactory.createEmptyBorder(8, 10, 8, 10)));
        ficha.add(new JLabel("Código de barras : " + prod.getCodigoBarras()));
        ficha.add(new JLabel("Producto         : " + prod.getNombre()));
        ficha.add(new JLabel("Categoría        : " + prod.getCategoria()));
        ficha.add(new JLabel(String.format("Precio actual    : $ %.2f", Double.valueOf(prod.getPrecioUnitario()))));
        ficha.add(new JLabel("Stock actual     : " + prod.getStockFormateado()));
        g.gridy = 0;
        panelCentro.add(ficha, g);

        int filaG = 1;
        if (prod.getStockActual() > 0.0) {
            JLabel lblAlertaStock = new JLabel(
                    "ATENCIÓN: Este producto aún tiene " + prod.getStockFormateado()
                            + " en stock y dejará de estar disponible para la venta.");
            lblAlertaStock.setOpaque(true);
            lblAlertaStock.setBackground(EstiloUI.colorSuperficieAdvertencia());
            lblAlertaStock.setForeground(EstiloUI.colorTextoAdvertencia());
            lblAlertaStock.setFont(new Font("SansSerif", Font.BOLD, 12));
            lblAlertaStock.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
            g.gridy = filaG++;
            panelCentro.add(lblAlertaStock, g);
        }

        JLabel lblMotivo = new JLabel("1. Motivo de eliminación (obligatorio, mín. 3 caracteres):");
        lblMotivo.setFont(EstiloUI.FUENTE_ETIQUETA);
        g.gridy = filaG++;
        panelCentro.add(lblMotivo, g);

        final JTextField txtMotivo = new JTextField(28);
        txtMotivo.setFont(EstiloUI.FUENTE_CAMPO);
        g.gridy = filaG++;
        panelCentro.add(txtMotivo, g);

        JLabel lblConf = new JLabel(
                "2. Para confirmar y evitar borrados por error, escriba ELIMINAR o el código ["
                        + prod.getCodigoBarras() + "]:");
        lblConf.setFont(EstiloUI.FUENTE_ETIQUETA);
        g.gridy = filaG++;
        panelCentro.add(lblConf, g);

        final JTextField txtConfirmacion = new JTextField(28);
        txtConfirmacion.setFont(new Font("SansSerif", Font.BOLD, 15));
        g.gridy = filaG++;
        panelCentro.add(txtConfirmacion, g);

        dlg.add(panelCentro, BorderLayout.CENTER);

        JPanel panelSur = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 8));
        panelSur.setBackground(EstiloUI.colorFondoVentana());

        JButton btnCancelar = new JButton("Cancelar");
        btnCancelar.setFont(EstiloUI.FUENTE_ETIQUETA);
        btnCancelar.addActionListener(e -> dlg.dispose());

        final JButton btnConfirmarBaja = new JButton("CONFIRMAR ELIMINACIÓN");
        btnConfirmarBaja.setFont(new Font("SansSerif", Font.BOLD, 13));
        btnConfirmarBaja.setBackground(EstiloUI.COLOR_BOTON_PELIGRO);
        btnConfirmarBaja.setForeground(Color.WHITE);
        btnConfirmarBaja.setEnabled(false);

        Runnable validarHabilitacion = () -> {
            String mot = txtMotivo.getText().trim();
            String confTxt = txtConfirmacion.getText().trim();
            boolean textoOk = "ELIMINAR".equalsIgnoreCase(confTxt)
                    || prod.getCodigoBarras().equalsIgnoreCase(confTxt);
            btnConfirmarBaja.setEnabled(mot.length() >= 3 && textoOk);
        };

        DocumentListener dl = new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { validarHabilitacion.run(); }
            @Override public void removeUpdate(DocumentEvent e) { validarHabilitacion.run(); }
            @Override public void changedUpdate(DocumentEvent e) { validarHabilitacion.run(); }
        };
        txtMotivo.getDocument().addDocumentListener(dl);
        txtConfirmacion.getDocument().addDocumentListener(dl);

        btnConfirmarBaja.addActionListener(e -> {
            String rta = controlador.eliminarProducto(prod.getCodigoBarras(), txtMotivo.getText().trim());
            dlg.dispose();
            if (rta.startsWith("OK:")) {
                JOptionPane.showMessageDialog(VentanaGestionProductos.this, rta,
                        "Producto Eliminado", JOptionPane.INFORMATION_MESSAGE);
                limpiarFormulario();
                cargarTablaCatalogo();
            } else {
                JOptionPane.showMessageDialog(VentanaGestionProductos.this, rta,
                        "No se pudo eliminar", JOptionPane.ERROR_MESSAGE);
            }
        });

        panelSur.add(btnCancelar);
        panelSur.add(btnConfirmarBaja);
        dlg.add(panelSur, BorderLayout.SOUTH);

        EstiloUI.ajustarDialogoAPantalla(dlg, this, 560, 440, 500, 390);
        dlg.setVisible(true);
    }

    /**
     * Prepara una copia controlada del producto actual como nueva variante/sabor o partida con otro precio,
     * limpiando el código de barras en edición para evitar sobrescribir el artículo original.
     */
    private void prepararDuplicadoControladoComoVariante() {
        String nombreBase = txtNombre.getText().trim();
        if (nombreBase.isEmpty()) {
            JOptionPane.showMessageDialog(this,
                    "Seleccione primero un producto de la tabla para duplicarlo como variante.",
                    "Seleccione un Producto Base", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        this.codigoEnEdicion = null;
        this.porcentajeObjetivoEditando = null;
        if (lblRecalculoIndividual != null && panelRecalculoIndividual != null) {
            lblRecalculoIndividual.setVisible(false);
            panelRecalculoIndividual.setVisible(false);
        }
        actualizarEstadoBotonEliminar();
        lblModoFormulario.setText("MODO: NUEVA VARIANTE (ASIGNE NUEVO CÓDIGO)");
        lblModoFormulario.setBackground(EstiloUI.colorSuperficieAdvertencia());
        lblModoFormulario.setForeground(EstiloUI.colorTextoAdvertencia());

        txtCodigoBarras.setText("");
        if (!nombreBase.toLowerCase().contains("variante")) {
            txtNombre.setText(nombreBase + " (Variante)");
        }
        txtStockInicial.setText("0");
        txtCodigoBarras.requestFocusInWindow();
    }

    private void seleccionarCategoriaEnCombo(String categoriaProducto) {
        if (categoriaProducto == null) {
            cmbCategoria.setSelectedIndex(0);
            return;
        }
        String buscada = categoriaProducto.trim();
        for (int i = 0; i < cmbCategoria.getItemCount(); i++) {
            String item = cmbCategoria.getItemAt(i);
            if (item.equalsIgnoreCase(buscada)
                    || (item.equalsIgnoreCase("Carnicería") && buscada.equalsIgnoreCase("Carniceria"))) {
                cmbCategoria.setSelectedIndex(i);
                return;
            }
        }
        cmbCategoria.setSelectedIndex(0);
    }

    /**
     * Diálogo modal de Modificar Precios con 3 modos claros:
     * 1) Mantener % de recargo (por nuevo precio de compra $ o aumento % de costo).
     * 2) Suma / Resta fija (+$X / -$X al precio de venta, recalculando el margen solo).
     * 3) Precio de venta directo (Fijar $X redondo, absorbiendo el cambio en el margen).
     * Incluye tabla en vivo y confirmación final mediante Vista Previa (Antes -> Después).
     */
    private void mostrarDialogoModificarPrecios() {
        Window ventanaPadre = SwingUtilities.getWindowAncestor(this);
        final JDialog dialogo = new JDialog(
                ventanaPadre,
                "Modificar Precios — 3 Modos con Vista Previa (Antes → Después)",
                JDialog.ModalityType.APPLICATION_MODAL);
        dialogo.setLayout(new BorderLayout(8, 8));
        dialogo.getContentPane().setBackground(EstiloUI.colorFondoVentana());

        JPanel panelTitulo = new JPanel(new BorderLayout());
        panelTitulo.setBackground(EstiloUI.COLOR_ENCABEZADO);
        panelTitulo.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));
        JLabel lblTit = new JLabel("ACTUALIZACIÓN DE PRECIOS — 3 MODOS CON VISTA PREVIA", SwingConstants.CENTER);
        lblTit.setFont(EstiloUI.FUENTE_SUBTITULO);
        lblTit.setForeground(Color.WHITE);
        panelTitulo.add(lblTit, BorderLayout.CENTER);
        dialogo.add(panelTitulo, BorderLayout.NORTH);

        JTabbedPane pestanas = new JTabbedPane();
        pestanas.setFont(new Font("SansSerif", Font.BOLD, 14));

        // =====================================================================
        // PESTAÑA 1: 3 MODOS CLAROS SOBRE PRODUCTOS SELECCIONADOS / FILTRADOS
        // =====================================================================
        JPanel tabLote = new JPanel(new BorderLayout(8, 8));
        tabLote.setBackground(Color.WHITE);
        tabLote.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));

        Set<String> codigosPreseleccionados = new HashSet<>();
        int[] filasSelMain = tablaProductos.getSelectedRows();
        if (filasSelMain != null && filasSelMain.length > 0) {
            for (int f : filasSelMain) {
                if (f >= 0 && f < listaProductosVisibles.size()) {
                    codigosPreseleccionados.add(listaProductosVisibles.get(f).getCodigoBarras());
                }
            }
        }

        String filtroInicial = txtBuscarNombre.getText().trim();

        JPanel barraFiltroSimilares = new JPanel(new BorderLayout(8, 4));
        barraFiltroSimilares.setBackground(new Color(245, 248, 252));
        barraFiltroSimilares.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(200, 212, 226), 1),
                BorderFactory.createEmptyBorder(6, 10, 6, 10)));

        JPanel panelFiltrosIzq = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        panelFiltrosIzq.setOpaque(false);
        JLabel lblFiltroSim = new JLabel("Buscar:");
        lblFiltroSim.setFont(EstiloUI.FUENTE_ETIQUETA);
        final JTextField txtFiltroSimilares = new JTextField(filtroInicial, 16);
        txtFiltroSimilares.setFont(EstiloUI.FUENTE_CAMPO);
        txtFiltroSimilares.setToolTipText("Ej: Galletitas, Manaos 3L");

        String[] catsFiltro = new String[CATEGORIAS_PERMITIDAS.length + 1];
        catsFiltro[0] = "Todas las categorías";
        System.arraycopy(CATEGORIAS_PERMITIDAS, 0, catsFiltro, 1, CATEGORIAS_PERMITIDAS.length);
        final JComboBox<String> cmbFiltroCat = new JComboBox<>(catsFiltro);
        cmbFiltroCat.setFont(new Font("SansSerif", Font.PLAIN, 13));

        panelFiltrosIzq.add(lblFiltroSim);
        panelFiltrosIzq.add(txtFiltroSimilares);
        panelFiltrosIzq.add(cmbFiltroCat);

        JPanel panelBtnsMarca = new JPanel(new GridLayout(1, 2, 6, 0));
        panelBtnsMarca.setOpaque(false);
        JButton btnMarcarVisibles = new JButton("Marcar visibles");
        btnMarcarVisibles.setFont(new Font("SansSerif", Font.BOLD, 12));
        JButton btnDesmarcarVisibles = new JButton("Desmarcar");
        btnDesmarcarVisibles.setFont(new Font("SansSerif", Font.PLAIN, 12));
        panelBtnsMarca.add(btnMarcarVisibles);
        panelBtnsMarca.add(btnDesmarcarVisibles);

        barraFiltroSimilares.add(panelFiltrosIzq, BorderLayout.CENTER);
        barraFiltroSimilares.add(panelBtnsMarca, BorderLayout.EAST);
        tabLote.add(barraFiltroSimilares, BorderLayout.NORTH);

        final List<Producto> catalogoCompleto = controlador.obtenerCatalogoProductos();
        final Set<String> codigosMarcados = new HashSet<>(codigosPreseleccionados);
        if (codigosMarcados.isEmpty() && !filtroInicial.isEmpty()) {
            String fLow = filtroInicial.toLowerCase();
            for (Producto p : catalogoCompleto) {
                if (p.getNombre().toLowerCase().contains(fLow)) {
                    codigosMarcados.add(p.getCodigoBarras());
                }
            }
        }

        String[] colsSim = new String[] {
            "Aplicar", "Producto", "Compra (Antes → Después)", "Venta (Antes → Después)", "Margen (Antes → Después)"
        };
        final List<Producto> productosEnTablaModal = new ArrayList<>();
        final DefaultTableModel modeloSimilares = new DefaultTableModel(colsSim, 0) {
            @Override
            public Class<?> getColumnClass(int columnIndex) {
                return columnIndex == 0 ? Boolean.class : String.class;
            }

            @Override
            public boolean isCellEditable(int row, int column) {
                return column == 0;
            }
        };

        final JTable tablaSimilares = EstiloUI.crearTabla(modeloSimilares);
        EstiloUI.configurarTabla(tablaSimilares);
        tablaSimilares.getColumnModel().getColumn(0).setMaxWidth(64);
        tablaSimilares.getColumnModel().getColumn(1).setPreferredWidth(220);
        tablaSimilares.getColumnModel().getColumn(2).setPreferredWidth(175);
        tablaSimilares.getColumnModel().getColumn(3).setPreferredWidth(185);
        tablaSimilares.getColumnModel().getColumn(4).setPreferredWidth(155);

        JScrollPane scrollSimilares = new JScrollPane(tablaSimilares);
        scrollSimilares.setPreferredSize(new Dimension(820, 210));
        tabLote.add(scrollSimilares, BorderLayout.CENTER);

        // Panel inferior: 3 Modos claros + sub-opción + redondeo comercial + valor y Vista Previa
        JPanel panelControles = new JPanel(new GridLayout(4, 1, 0, 6));
        panelControles.setBackground(new Color(255, 248, 225));
        panelControles.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(EstiloUI.COLOR_BOTON_ADVERTENCIA, 2),
                BorderFactory.createEmptyBorder(8, 12, 8, 12)));

        // Fila 1: Los 3 modos principales
        JPanel filaModos = new JPanel(new GridLayout(1, 3, 8, 0));
        filaModos.setOpaque(false);

        final JRadioButton rbModoMantenerPct = new JRadioButton("1. Mantener % de recargo", true);
        final JRadioButton rbModoSumaFija = new JRadioButton("2. Suma fija en venta (+$ / -$)", false);
        final JRadioButton rbModoFijarVenta = new JRadioButton("3. Precio de venta directo (=$)", false);
        rbModoMantenerPct.setFont(EstiloUI.FUENTE_ETIQUETA);
        rbModoSumaFija.setFont(EstiloUI.FUENTE_ETIQUETA);
        rbModoFijarVenta.setFont(EstiloUI.FUENTE_ETIQUETA);
        rbModoMantenerPct.setOpaque(false);
        rbModoSumaFija.setOpaque(false);
        rbModoFijarVenta.setOpaque(false);

        ButtonGroup grpModos = new ButtonGroup();
        grpModos.add(rbModoMantenerPct);
        grpModos.add(rbModoSumaFija);
        grpModos.add(rbModoFijarVenta);

        filaModos.add(rbModoMantenerPct);
        filaModos.add(rbModoSumaFija);
        filaModos.add(rbModoFijarVenta);

        // Fila 2: Sub-selector contextual + explicación corta del modo elegido
        JPanel filaSubOpciones = new JPanel(new BorderLayout(10, 0));
        filaSubOpciones.setOpaque(false);

        final JComboBox<String> cmbSubModo = new JComboBox<>();
        cmbSubModo.setFont(new Font("SansSerif", Font.BOLD, 13));
        cmbSubModo.setPreferredSize(new Dimension(245, 30));

        final JLabel lblAyudaModo = new JLabel("");
        lblAyudaModo.setFont(new Font("SansSerif", Font.ITALIC, 12));
        lblAyudaModo.setForeground(new Color(60, 70, 85));

        filaSubOpciones.add(cmbSubModo, BorderLayout.WEST);
        filaSubOpciones.add(lblAyudaModo, BorderLayout.CENTER);

        // Fila 3: Selector de Redondeo Escalonado Comercial
        JPanel filaRedondeo = new JPanel(new BorderLayout(10, 0));
        filaRedondeo.setOpaque(false);
        JLabel lblRedondeo = new JLabel("Redondeo comercial (al mantener %):");
        lblRedondeo.setFont(EstiloUI.FUENTE_ETIQUETA);
        final JComboBox<ModoRedondeoPrecio> cmbRedondeoLote = new JComboBox<>(ModoRedondeoPrecio.values());
        cmbRedondeoLote.setFont(new Font("SansSerif", Font.BOLD, 13));
        cmbRedondeoLote.setSelectedItem(controlador.getModoRedondeoDefecto());
        JLabel lblEscalonesInfo = new JLabel("<$500→$10 | $500-$1999→$50 | $2000-$9999→$100 | ≥$10000→$500");
        lblEscalonesInfo.setFont(new Font("SansSerif", Font.PLAIN, 11));
        lblEscalonesInfo.setForeground(EstiloUI.colorTextoSecundario());
        filaRedondeo.add(lblRedondeo, BorderLayout.WEST);
        filaRedondeo.add(cmbRedondeoLote, BorderLayout.CENTER);
        filaRedondeo.add(lblEscalonesInfo, BorderLayout.EAST);

        // Fila 4: Valor + contador + botón Vista Previa y Confirmar
        JPanel filaEntradaYBoton = new JPanel(new GridBagLayout());
        filaEntradaYBoton.setOpaque(false);

        final JLabel lblValorEntrada = new JLabel("Nuevo Costo ($):");
        lblValorEntrada.setFont(EstiloUI.FUENTE_SUBTITULO);

        final JTextField txtValorAjuste = new JTextField("1200.00", 8);
        txtValorAjuste.setFont(new Font("Monospaced", Font.BOLD, 18));
        txtValorAjuste.setHorizontalAlignment(SwingConstants.RIGHT);
        txtValorAjuste.setPreferredSize(new Dimension(135, 36));
        txtValorAjuste.setMinimumSize(new Dimension(115, 34));
        txtValorAjuste.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(EstiloUI.COLOR_BOTON_PRIMARIO, 2),
                BorderFactory.createEmptyBorder(2, 8, 2, 8)));

        final JLabel lblResumenMarcados = new JLabel("Seleccionados: 0");
        lblResumenMarcados.setFont(new Font("SansSerif", Font.BOLD, 13));

        JButton btnRevisarYConfirmar = new JButton("Vista Previa (Antes → Después) y Guardar");
        btnRevisarYConfirmar.setFont(new Font("SansSerif", Font.BOLD, 13));
        btnRevisarYConfirmar.setBackground(EstiloUI.COLOR_BOTON_EXITO);
        btnRevisarYConfirmar.setForeground(Color.WHITE);
        btnRevisarYConfirmar.setFocusPainted(false);
        btnRevisarYConfirmar.setPreferredSize(new Dimension(310, 36));

        GridBagConstraints gbcM = new GridBagConstraints();
        gbcM.gridy = 0;
        gbcM.anchor = GridBagConstraints.WEST;

        gbcM.gridx = 0;
        gbcM.insets = new Insets(0, 0, 0, 8);
        filaEntradaYBoton.add(lblValorEntrada, gbcM);

        gbcM.gridx = 1;
        gbcM.insets = new Insets(0, 0, 0, 14);
        filaEntradaYBoton.add(txtValorAjuste, gbcM);

        gbcM.gridx = 2;
        gbcM.weightx = 1.0;
        gbcM.fill = GridBagConstraints.HORIZONTAL;
        gbcM.insets = new Insets(0, 0, 0, 10);
        filaEntradaYBoton.add(lblResumenMarcados, gbcM);

        gbcM.gridx = 3;
        gbcM.weightx = 0.0;
        gbcM.fill = GridBagConstraints.NONE;
        gbcM.anchor = GridBagConstraints.EAST;
        gbcM.insets = new Insets(0, 0, 0, 0);
        filaEntradaYBoton.add(btnRevisarYConfirmar, gbcM);

        panelControles.add(filaModos);
        panelControles.add(filaSubOpciones);
        panelControles.add(filaRedondeo);
        panelControles.add(filaEntradaYBoton);
        tabLote.add(panelControles, BorderLayout.SOUTH);

        final boolean[] actualizandoTablaModal = new boolean[] { false };
        final boolean[] actualizandoSubCombo = new boolean[] { false };

        java.util.function.Supplier<ModoAjustePrecio> resolverModoActual = () -> {
            if (rbModoMantenerPct.isSelected()) {
                return cmbSubModo.getSelectedIndex() == 1
                        ? ModoAjustePrecio.MANTENER_MARGEN_PORCENTAJE_COSTO
                        : ModoAjustePrecio.MANTENER_MARGEN_NUEVO_COSTO;
            }
            if (rbModoSumaFija.isSelected()) {
                return cmbSubModo.getSelectedIndex() == 1
                        ? ModoAjustePrecio.RESTAR_MONTO
                        : ModoAjustePrecio.SUMAR_MONTO;
            }
            return ModoAjustePrecio.FIJAR_PRECIO;
        };

        Runnable refrescarTablaSimilares = () -> {
            actualizandoTablaModal[0] = true;
            modeloSimilares.setRowCount(0);
            productosEnTablaModal.clear();

            String filtro = txtFiltroSimilares.getText().trim().toLowerCase();
            String catSel = cmbFiltroCat.getSelectedIndex() > 0 && cmbFiltroCat.getSelectedItem() != null
                    ? cmbFiltroCat.getSelectedItem().toString()
                    : "";

            ModoAjustePrecio modoActual = resolverModoActual.get();
            BigDecimal valorPreview = null;
            try {
                double v = Double.parseDouble(
                        txtValorAjuste.getText().trim().replace("$", "").replace("%", "").replace(",", "."));
                if (!Double.isNaN(v) && !Double.isInfinite(v)) {
                    valorPreview = MonedaUtil.redondearMoneda(v);
                }
            } catch (NumberFormatException exIgnorado) {
                valorPreview = null;
            }

            for (int i = 0; i < catalogoCompleto.size(); i++) {
                Producto p = catalogoCompleto.get(i);
                if (!catSel.isEmpty() && !p.getCategoria().equalsIgnoreCase(catSel)) {
                    continue;
                }
                if (!filtro.isEmpty()) {
                    boolean coincide = p.getNombre().toLowerCase().contains(filtro)
                            || p.getCategoria().toLowerCase().contains(filtro);
                    if (!coincide) {
                        continue;
                    }
                }
                productosEnTablaModal.add(p);
                boolean marcado = codigosMarcados.contains(p.getCodigoBarras());

                String colCompra;
                String colVenta;
                String colMargen;

                if (marcado && valorPreview != null) {
                    ModoRedondeoPrecio modoRed = (ModoRedondeoPrecio) cmbRedondeoLote.getSelectedItem();
                    VistaPreviaAjustePrecio sim = VistaPreviaAjustePrecio.simular(p, valorPreview, modoActual, modoRed);
                    if (sim.isValido()) {
                        colCompra = formatearTransicionMoneda(sim.getCostoAntes(), sim.getCostoDespues(),
                                sim.tieneCostoAntes(), sim.tieneCostoDespues());
                        colVenta = String.format("$ %.2f → $ %.2f",
                                Double.valueOf(sim.getVentaAntes().doubleValue()),
                                Double.valueOf(sim.getVentaDespues().doubleValue()));
                        colMargen = formatearTransicionMargen(sim);
                    } else {
                        colCompra = p.tienePrecioCosto()
                                ? String.format("$ %.2f", Double.valueOf(p.getPrecioCosto()))
                                : "Sin costo";
                        colVenta = "⚠ " + sim.getObservacion();
                        colMargen = "—";
                    }
                } else {
                    colCompra = p.tienePrecioCosto()
                            ? String.format("$ %.2f", Double.valueOf(p.getPrecioCosto()))
                            : "—";
                    colVenta = String.format("$ %.2f", Double.valueOf(p.getPrecioUnitario()));
                    colMargen = p.tienePrecioCosto()
                            ? String.format("%+.1f%%", Double.valueOf(p.getPorcentajeMargenSobreCosto()))
                            : "—";
                }

                modeloSimilares.addRow(new Object[] {
                    Boolean.valueOf(marcado),
                    p.getNombre(),
                    colCompra,
                    colVenta,
                    colMargen
                });
            }
            lblResumenMarcados.setText("Seleccionados: " + codigosMarcados.size() + " artículo(s)");
            actualizandoTablaModal[0] = false;
        };

        Runnable actualizarControlesPorModo = () -> {
            actualizandoSubCombo[0] = true;
            cmbSubModo.removeAllItems();
            if (rbModoMantenerPct.isSelected()) {
                cmbSubModo.addItem("Nuevo precio de compra ($)");
                cmbSubModo.addItem("Aumento porcentual de costo (+%)");
                cmbSubModo.setVisible(true);
                cmbSubModo.setSelectedIndex(0);
                lblValorEntrada.setText("Nuevo Costo ($):");
                txtValorAjuste.setText("1200.00");
                lblAyudaModo.setText("Ej: costo pasó de $1.000 a $1.200 con 40% → venta sube sola a $1.680.");
            } else if (rbModoSumaFija.isSelected()) {
                cmbSubModo.addItem("Sumar a la venta (+$)");
                cmbSubModo.addItem("Restar a la venta (-$)");
                cmbSubModo.setVisible(true);
                cmbSubModo.setSelectedIndex(0);
                lblValorEntrada.setText("Monto Fijo ($):");
                txtValorAjuste.setText("200.00");
                lblAyudaModo.setText("Suma/resta un monto fijo al precio de venta y recalcula el nuevo margen solo.");
            } else {
                cmbSubModo.addItem("Precio redondo directo (=$)");
                cmbSubModo.setVisible(false);
                lblValorEntrada.setText("Nuevo Precio ($):");
                txtValorAjuste.setText("2500.00");
                lblAyudaModo.setText("Fija el nuevo precio en mostrador y el sistema absorbe el cambio en el margen.");
            }
            cmbRedondeoLote.setEnabled(rbModoMantenerPct.isSelected());
            actualizandoSubCombo[0] = false;
            refrescarTablaSimilares.run();
        };

        cmbRedondeoLote.addActionListener(e -> refrescarTablaSimilares.run());

        cmbSubModo.addActionListener(e -> {
            if (actualizandoSubCombo[0]) {
                return;
            }
            if (rbModoMantenerPct.isSelected()) {
                if (cmbSubModo.getSelectedIndex() == 1) {
                    lblValorEntrada.setText("Aumento (%):");
                    txtValorAjuste.setText("20");
                    lblAyudaModo.setText("Sube costo y venta en el mismo % manteniendo exactamente el margen actual.");
                } else {
                    lblValorEntrada.setText("Nuevo Costo ($):");
                    txtValorAjuste.setText("1200.00");
                    lblAyudaModo.setText("Ej: costo pasó de $1.000 a $1.200 con 40% → venta sube sola a $1.680.");
                }
            }
            refrescarTablaSimilares.run();
        });

        modeloSimilares.addTableModelListener(e -> {
            if (actualizandoTablaModal[0]) {
                return;
            }
            int fila = e.getFirstRow();
            if (fila >= 0 && fila < productosEnTablaModal.size() && e.getColumn() == 0) {
                Boolean val = (Boolean) modeloSimilares.getValueAt(fila, 0);
                String cod = productosEnTablaModal.get(fila).getCodigoBarras();
                if (Boolean.TRUE.equals(val)) {
                    codigosMarcados.add(cod);
                } else {
                    codigosMarcados.remove(cod);
                }
                SwingUtilities.invokeLater(refrescarTablaSimilares);
            }
        });

        txtFiltroSimilares.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { refrescarTablaSimilares.run(); }
            @Override public void removeUpdate(DocumentEvent e) { refrescarTablaSimilares.run(); }
            @Override public void changedUpdate(DocumentEvent e) { refrescarTablaSimilares.run(); }
        });
        cmbFiltroCat.addActionListener(e -> refrescarTablaSimilares.run());
        txtValorAjuste.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { refrescarTablaSimilares.run(); }
            @Override public void removeUpdate(DocumentEvent e) { refrescarTablaSimilares.run(); }
            @Override public void changedUpdate(DocumentEvent e) { refrescarTablaSimilares.run(); }
        });

        rbModoMantenerPct.addActionListener(e -> actualizarControlesPorModo.run());
        rbModoSumaFija.addActionListener(e -> actualizarControlesPorModo.run());
        rbModoFijarVenta.addActionListener(e -> actualizarControlesPorModo.run());

        btnMarcarVisibles.addActionListener(e -> {
            for (Producto p : productosEnTablaModal) {
                codigosMarcados.add(p.getCodigoBarras());
            }
            refrescarTablaSimilares.run();
        });

        btnDesmarcarVisibles.addActionListener(e -> {
            for (Producto p : productosEnTablaModal) {
                codigosMarcados.remove(p.getCodigoBarras());
            }
            refrescarTablaSimilares.run();
        });

        btnRevisarYConfirmar.addActionListener(e -> {
            if (codigosMarcados.isEmpty()) {
                JOptionPane.showMessageDialog(dialogo,
                        "Marque al menos un producto en la columna 'Aplicar'.",
                        "Sin selección", JOptionPane.WARNING_MESSAGE);
                return;
            }
            try {
                double valor = Double.parseDouble(
                        txtValorAjuste.getText().trim().replace("$", "").replace("%", "").replace(",", "."));
                ModoAjustePrecio modo = resolverModoActual.get();
                ModoRedondeoPrecio modoRed = (ModoRedondeoPrecio) cmbRedondeoLote.getSelectedItem();
                List<String> listaCodigos = new ArrayList<>(codigosMarcados);
                List<VistaPreviaAjustePrecio> preview = controlador.previsualizarAjustePreciosEnLote(
                        listaCodigos, valor, modo, modoRed);

                if (!confirmarConVistaPreviaAntesDespues(dialogo, preview, "Confirmar Ajuste de Precios")) {
                    return;
                }

                String respuesta = controlador.aplicarAjustePreciosEnLote(listaCodigos, valor, modo, modoRed);
                if (respuesta.startsWith("OK:")) {
                    cargarTablaCatalogo();
                    JOptionPane.showMessageDialog(dialogo, respuesta,
                            "Precios Actualizados", JOptionPane.INFORMATION_MESSAGE);
                    dialogo.dispose();
                } else {
                    JOptionPane.showMessageDialog(dialogo, respuesta,
                            "Atención", JOptionPane.WARNING_MESSAGE);
                }
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(dialogo,
                        "Ingrese un valor numérico válido (ej. 1200, 200 o 20).",
                        "Valor Inválido", JOptionPane.ERROR_MESSAGE);
            }
        });

        actualizarControlesPorModo.run();

        // =====================================================================
        // PESTAÑA 2: AJUSTE POR CATEGORÍA COMPLETA (%) CON VISTA PREVIA
        // =====================================================================
        JPanel tabCategoriaPct = new JPanel(new BorderLayout(12, 12));
        tabCategoriaPct.setBackground(Color.WHITE);
        tabCategoriaPct.setBorder(BorderFactory.createEmptyBorder(18, 24, 18, 24));

        JPanel panelCamposPct = new JPanel(new GridBagLayout());
        panelCamposPct.setOpaque(false);

        JLabel lblCat = new JLabel("1. Categoría completa:");
        lblCat.setFont(EstiloUI.FUENTE_ETIQUETA);
        final JComboBox<String> cmbCatModal = new JComboBox<>(CATEGORIAS_PERMITIDAS);
        cmbCatModal.setFont(EstiloUI.FUENTE_CAMPO);

        JLabel lblPorc = new JLabel("2. Porcentaje a aplicar (%):");
        lblPorc.setFont(EstiloUI.FUENTE_SUBTITULO);
        final JTextField txtPorcentajeModal = new JTextField("10.0", 10);
        txtPorcentajeModal.setFont(new Font("Monospaced", Font.BOLD, 18));
        txtPorcentajeModal.setHorizontalAlignment(SwingConstants.RIGHT);
        txtPorcentajeModal.setPreferredSize(new Dimension(160, 36));
        txtPorcentajeModal.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(EstiloUI.COLOR_BOTON_PRIMARIO, 2),
                BorderFactory.createEmptyBorder(2, 8, 2, 8)));

        JLabel lblAccion = new JLabel("3. Tipo de ajuste:");
        lblAccion.setFont(EstiloUI.FUENTE_ETIQUETA);

        JPanel panelRadios = new JPanel(new GridLayout(1, 2, 12, 0));
        panelRadios.setOpaque(false);
        final JRadioButton rbAumenta = new JRadioButton("Aumenta (+% manteniendo margen)", true);
        rbAumenta.setFont(EstiloUI.FUENTE_ETIQUETA);
        rbAumenta.setOpaque(false);
        final JRadioButton rbDisminuye = new JRadioButton("Disminuye (-% manteniendo margen)", false);
        rbDisminuye.setFont(EstiloUI.FUENTE_ETIQUETA);
        rbDisminuye.setOpaque(false);

        ButtonGroup grupoAjuste = new ButtonGroup();
        grupoAjuste.add(rbAumenta);
        grupoAjuste.add(rbDisminuye);
        panelRadios.add(rbAumenta);
        panelRadios.add(rbDisminuye);

        JLabel lblRedondeoCat = new JLabel("4. Redondeo comercial:");
        lblRedondeoCat.setFont(EstiloUI.FUENTE_ETIQUETA);
        final JComboBox<ModoRedondeoPrecio> cmbRedondeoCat = new JComboBox<>(ModoRedondeoPrecio.values());
        cmbRedondeoCat.setFont(EstiloUI.FUENTE_CAMPO);
        cmbRedondeoCat.setSelectedItem(controlador.getModoRedondeoDefecto());

        agregarFilaModalPorcentaje(panelCamposPct, 0, lblCat, cmbCatModal);
        agregarFilaModalPorcentaje(panelCamposPct, 1, lblPorc, txtPorcentajeModal);
        agregarFilaModalPorcentaje(panelCamposPct, 2, lblAccion, panelRadios);
        agregarFilaModalPorcentaje(panelCamposPct, 3, lblRedondeoCat, cmbRedondeoCat);

        JButton btnConfirmarPct = new JButton("Vista Previa (Antes → Después) y Aplicar");
        btnConfirmarPct.setFont(new Font("SansSerif", Font.BOLD, 15));
        btnConfirmarPct.setBackground(EstiloUI.COLOR_BOTON_EXITO);
        btnConfirmarPct.setForeground(Color.WHITE);
        btnConfirmarPct.setFocusPainted(false);
        btnConfirmarPct.setPreferredSize(new Dimension(350, 42));
        btnConfirmarPct.addActionListener(e -> {
            try {
                String catSeleccionada = cmbCatModal.getSelectedItem() != null
                        ? cmbCatModal.getSelectedItem().toString()
                        : "";
                double porcentaje = Double.parseDouble(
                        txtPorcentajeModal.getText().trim().replace("%", "").replace(",", "."));
                if (porcentaje <= 0.0) {
                    JOptionPane.showMessageDialog(dialogo, "El porcentaje debe ser mayor a 0%.");
                    return;
                }
                double valorConSigno = rbAumenta.isSelected() ? porcentaje : -porcentaje;
                ModoRedondeoPrecio modoRedCat = (ModoRedondeoPrecio) cmbRedondeoCat.getSelectedItem();

                List<String> codsCategoria = new ArrayList<>();
                for (Producto p : catalogoCompleto) {
                    if (p.getCategoria().equalsIgnoreCase(catSeleccionada)) {
                        codsCategoria.add(p.getCodigoBarras());
                    }
                }
                if (codsCategoria.isEmpty()) {
                    JOptionPane.showMessageDialog(dialogo,
                            "No hay productos activos en la categoría '" + catSeleccionada + "'.",
                            "Sin productos", JOptionPane.INFORMATION_MESSAGE);
                    return;
                }

                List<VistaPreviaAjustePrecio> previewCat = controlador.previsualizarAjustePreciosEnLote(
                        codsCategoria, valorConSigno, ModoAjustePrecio.MANTENER_MARGEN_PORCENTAJE_COSTO, modoRedCat);
                if (!confirmarConVistaPreviaAntesDespues(
                        dialogo, previewCat, "Vista Previa — Categoría " + catSeleccionada)) {
                    return;
                }

                String respuesta = controlador.aplicarAjustePreciosEnLote(
                        codsCategoria, valorConSigno, ModoAjustePrecio.MANTENER_MARGEN_PORCENTAJE_COSTO, modoRedCat);
                if (respuesta.startsWith("OK:")) {
                    cargarTablaCatalogo();
                    JOptionPane.showMessageDialog(dialogo, respuesta,
                            "Precios Actualizados", JOptionPane.INFORMATION_MESSAGE);
                    dialogo.dispose();
                } else {
                    JOptionPane.showMessageDialog(dialogo, respuesta,
                            "Atención", JOptionPane.WARNING_MESSAGE);
                }
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(dialogo,
                        "Ingrese un porcentaje numérico válido mayor a 0 (ej. 10 o 15.5).",
                        "Porcentaje Inválido", JOptionPane.ERROR_MESSAGE);
            }
        });

        GridBagConstraints gbcBtnPct = new GridBagConstraints();
        gbcBtnPct.gridx = 0;
        gbcBtnPct.gridy = 4;
        gbcBtnPct.gridwidth = 2;
        gbcBtnPct.anchor = GridBagConstraints.EAST;
        gbcBtnPct.insets = new Insets(18, 0, 0, 0);
        panelCamposPct.add(btnConfirmarPct, gbcBtnPct);

        tabCategoriaPct.add(panelCamposPct, BorderLayout.NORTH);

        pestanas.addTab("1. Ajuste en Lote (3 Modos Claros)", tabLote);
        pestanas.addTab("2. Categoría Completa (%)", tabCategoriaPct);
        dialogo.add(pestanas, BorderLayout.CENTER);

        JPanel panelCerrar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 4));
        panelCerrar.setBackground(EstiloUI.colorFondoVentana());
        JButton btnCerrarModal = new JButton("Cerrar");
        btnCerrarModal.setFont(EstiloUI.FUENTE_ETIQUETA);
        btnCerrarModal.addActionListener(e -> dialogo.dispose());
        panelCerrar.add(btnCerrarModal);
        dialogo.add(panelCerrar, BorderLayout.SOUTH);

        EstiloUI.ajustarDialogoAPantalla(dialogo, this, 920, 580, 740, 480);
        dialogo.setVisible(true);
    }

    /**
     * Muestra la pantalla de confirmación final "Antes -> Después" antes de persistir
     * cualquier cambio masivo de precios. Bloquea la confirmación si algún ítem es inválido.
     */
    private boolean confirmarConVistaPreviaAntesDespues(Window padre,
                                                        List<VistaPreviaAjustePrecio> preview,
                                                        String titulo) {
        if (preview == null || preview.isEmpty()) {
            JOptionPane.showMessageDialog(padre, "No hay productos para previsualizar.");
            return false;
        }

        final boolean[] confirmado = new boolean[] { false };
        final JDialog dlg = new JDialog(padre, titulo + " — Vista Previa (Antes → Después)",
                JDialog.ModalityType.APPLICATION_MODAL);
        dlg.setLayout(new BorderLayout(8, 8));
        dlg.getContentPane().setBackground(EstiloUI.colorFondoVentana());

        int cantidadInvalidos = 0;
        String[] cols = new String[] {
            "Producto", "Compra (Antes → Después)", "Precio Anterior",
            "Calculado (sin redondeo)", "Precio Final (redondeado)", "Margen Real (Obj.)", "Estado"
        };
        DefaultTableModel modPrev = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        for (VistaPreviaAjustePrecio item : preview) {
            if (!item.isValido()) {
                cantidadInvalidos++;
            }
            String compraTxt = formatearTransicionMoneda(
                    item.getCostoAntes(), item.getCostoDespues(),
                    item.tieneCostoAntes(), item.tieneCostoDespues());
            String precioAntTxt = String.format("$ %.2f", Double.valueOf(item.getVentaAntes().doubleValue()));
            String calculadoTxt = item.isValido()
                    ? String.format("$ %.2f", Double.valueOf(item.getVentaBrutaCalculada().doubleValue()))
                    : "—";
            String finalTxt = item.isValido()
                    ? String.format("$ %.2f", Double.valueOf(item.getVentaDespues().doubleValue()))
                    : "INVÁLIDO";
            String margenTxt = item.isValido() ? formatearMargenRealYObjetivo(item) : "—";
            modPrev.addRow(new Object[] {
                item.getNombre(),
                compraTxt,
                precioAntTxt,
                calculadoTxt,
                finalTxt,
                margenTxt,
                item.isValido() ? item.getObservacion() : ("ERROR: " + item.getObservacion())
            });
        }

        JPanel panelEnc = new JPanel(new BorderLayout());
        panelEnc.setBackground(cantidadInvalidos > 0 ? EstiloUI.COLOR_BOTON_PELIGRO : EstiloUI.COLOR_ENCABEZADO);
        panelEnc.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));
        JLabel lblEnc = new JLabel(
                cantidadInvalidos > 0
                        ? ("VISTA PREVIA: " + cantidadInvalidos + " producto(s) con error — corrija antes de guardar")
                        : ("VISTA PREVIA ANTES → DESPUÉS (" + preview.size() + " producto(s) a actualizar)"),
                SwingConstants.CENTER);
        lblEnc.setFont(new Font("SansSerif", Font.BOLD, 15));
        lblEnc.setForeground(Color.WHITE);
        panelEnc.add(lblEnc, BorderLayout.CENTER);
        dlg.add(panelEnc, BorderLayout.NORTH);

        JTable tablaPrev = EstiloUI.crearTabla(modPrev);
        EstiloUI.configurarTabla(tablaPrev);
        tablaPrev.getColumnModel().getColumn(0).setPreferredWidth(190);
        tablaPrev.getColumnModel().getColumn(1).setPreferredWidth(145);
        tablaPrev.getColumnModel().getColumn(2).setPreferredWidth(110);
        tablaPrev.getColumnModel().getColumn(3).setPreferredWidth(140);
        tablaPrev.getColumnModel().getColumn(4).setPreferredWidth(145);
        tablaPrev.getColumnModel().getColumn(5).setPreferredWidth(145);
        tablaPrev.getColumnModel().getColumn(6).setPreferredWidth(120);
        JScrollPane spPrev = new JScrollPane(tablaPrev);
        spPrev.setBorder(BorderFactory.createEmptyBorder(4, 12, 4, 12));
        dlg.add(spPrev, BorderLayout.CENTER);

        JPanel panelSur = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 8));
        panelSur.setBackground(EstiloUI.colorFondoVentana());

        JButton btnVolver = new JButton("Volver y Editar");
        btnVolver.setFont(EstiloUI.FUENTE_ETIQUETA);
        btnVolver.addActionListener(e -> {
            confirmado[0] = false;
            dlg.dispose();
        });

        JButton btnGuardarDefinitivo = new JButton("CONFIRMAR Y GUARDAR CAMBIOS");
        btnGuardarDefinitivo.setFont(new Font("SansSerif", Font.BOLD, 14));
        btnGuardarDefinitivo.setBackground(EstiloUI.COLOR_BOTON_EXITO);
        btnGuardarDefinitivo.setForeground(Color.WHITE);
        btnGuardarDefinitivo.setEnabled(cantidadInvalidos == 0);
        btnGuardarDefinitivo.addActionListener(e -> {
            confirmado[0] = true;
            dlg.dispose();
        });

        panelSur.add(btnVolver);
        panelSur.add(btnGuardarDefinitivo);
        dlg.add(panelSur, BorderLayout.SOUTH);

        EstiloUI.ajustarDialogoAPantalla(dlg, padre, 1040, 480, 760, 380);
        dlg.setVisible(true);
        return confirmado[0];
    }

    private String formatearMargenRealYObjetivo(VistaPreviaAjustePrecio sim) {
        if (!sim.tieneCostoDespues()) {
            return "—";
        }
        String realTxt = String.format("%+.1f%%", Double.valueOf(sim.getMargenDespuesPct().doubleValue()));
        BigDecimal obj = sim.getPorcentajeObjetivoDespues();
        if (obj != null && obj.subtract(sim.getMargenDespuesPct()).abs().compareTo(new BigDecimal("0.05")) > 0) {
            return realTxt + String.format(" (Obj. %.1f%%)", Double.valueOf(obj.doubleValue()));
        }
        return realTxt;
    }

    private void recalcularVentaIndividualConRedondeo() {
        if (codigoEnEdicion == null || codigoEnEdicion.trim().isEmpty()) {
            return;
        }
        try {
            double nuevoCosto = Double.parseDouble(txtPrecioCosto.getText().trim().replace(",", "."));
            if (nuevoCosto <= 0.0) {
                JOptionPane.showMessageDialog(this, "Ingrese un Precio de Compra mayor a $0.00 para recalcular.");
                return;
            }
            ModoRedondeoPrecio modoRed = (ModoRedondeoPrecio) cmbRedondeoIndividual.getSelectedItem();
            VistaPreviaAjustePrecio sim = controlador.simularAjusteIndividualPorCosto(
                    codigoEnEdicion, nuevoCosto, modoRed);
            if (sim == null || !sim.isValido()) {
                JOptionPane.showMessageDialog(this,
                        sim != null ? sim.getObservacion() : "No se pudo simular el ajuste de precio.",
                        "Atención", JOptionPane.WARNING_MESSAGE);
                return;
            }

            List<VistaPreviaAjustePrecio> listaUna = new ArrayList<>();
            listaUna.add(sim);
            Window padre = SwingUtilities.getWindowAncestor(this);
            if (!confirmarConVistaPreviaAntesDespues(padre, listaUna, "Recálculo Individual con Redondeo")) {
                return;
            }

            actualizandoPrecioAutomaticamente = true;
            try {
                txtPrecio.setText(sim.getVentaDespues().toPlainString());
                porcentajeObjetivoEditando = sim.getPorcentajeObjetivoDespues();
            } finally {
                actualizandoPrecioAutomaticamente = false;
            }
            actualizarEtiquetaMargenEnVivo();
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "Ingrese un Precio de Compra numérico válido.");
        }
    }

    private String formatearTransicionMoneda(BigDecimal antes, BigDecimal despues,
                                             boolean tieneAntes, boolean tieneDespues) {
        if (!tieneAntes && !tieneDespues) {
            return "—";
        }
        String a = tieneAntes ? String.format("$ %.2f", Double.valueOf(antes.doubleValue())) : "$ 0.00";
        String d = tieneDespues ? String.format("$ %.2f", Double.valueOf(despues.doubleValue())) : "$ 0.00";
        if (antes.compareTo(despues) == 0) {
            return a + " (igual)";
        }
        return a + " → " + d;
    }

    private String formatearTransicionMargen(VistaPreviaAjustePrecio sim) {
        if (!sim.tieneCostoAntes() && !sim.tieneCostoDespues()) {
            return "—";
        }
        String mAntes = sim.tieneCostoAntes()
                ? String.format("%+.1f%%", Double.valueOf(sim.getMargenAntesPct().doubleValue()))
                : "—";
        String mDesp = sim.tieneCostoDespues()
                ? String.format("%+.1f%%", Double.valueOf(sim.getMargenDespuesPct().doubleValue()))
                : "—";
        if (mAntes.equals(mDesp)) {
            return mDesp + " (mantiene)";
        }
        return mAntes + " → " + mDesp;
    }

    private void agregarFilaModalPorcentaje(JPanel panel, int fila, JLabel etiqueta, JComponent campo) {
        GridBagConstraints gbcL = new GridBagConstraints();
        gbcL.gridx = 0;
        gbcL.gridy = fila;
        gbcL.anchor = GridBagConstraints.WEST;
        gbcL.insets = new Insets(8, 4, 8, 16);
        panel.add(etiqueta, gbcL);

        GridBagConstraints gbcC = new GridBagConstraints();
        gbcC.gridx = 1;
        gbcC.gridy = fila;
        gbcC.weightx = 1.0;
        gbcC.fill = GridBagConstraints.HORIZONTAL;
        gbcC.insets = new Insets(8, 0, 8, 4);
        panel.add(campo, gbcC);
    }

    public void alMostrarPanel() {
        cargarTablaCatalogo();
        txtCodigoBarras.requestFocusInWindow();
    }

    private void guardarProductoActual() {
        try {
            String codigo = txtCodigoBarras.getText().trim();
            String nombre = txtNombre.getText().trim();
            String categoria = cmbCategoria.getSelectedItem() != null
                    ? cmbCategoria.getSelectedItem().toString()
                    : CATEGORIAS_PERMITIDAS[0];
            double precio = Double.parseDouble(txtPrecio.getText().trim().replace(",", "."));
            String rawCosto = txtPrecioCosto.getText().trim().replace(",", ".");
            double precioCosto = rawCosto.isEmpty() ? 0.0 : Double.parseDouble(rawCosto);
            double stock = Double.parseDouble(txtStockInicial.getText().trim().replace(",", "."));
            double minimo = Double.parseDouble(txtStockMinimo.getText().trim().replace(",", "."));
            boolean esPesable = chkEsPesable.isSelected();

            // 1. Control contra sobrescritura accidental cuando no se estaba editando ese código
            Producto yaPorCodigo = controlador.buscarProductoPorCodigo(codigo);
            if (yaPorCodigo != null && (codigoEnEdicion == null || !codigoEnEdicion.equals(codigo))) {
                int confirmarSobrescritura = JOptionPane.showConfirmDialog(
                        this,
                        String.format(
                                "El código '%s' ya pertenece al producto '%s' (Precio actual: $ %.2f | Stock: %s).\n\n"
                                + "¿Desea ACTUALIZAR ese producto existente?\n"
                                + "(Elija 'No' si desea asignarle un código distinto para mantener ambos artículos con precios separados).",
                                codigo, yaPorCodigo.getNombre(),
                                Double.valueOf(yaPorCodigo.getPrecioUnitario()),
                                yaPorCodigo.getStockFormateado()),
                        "Código de Barras Ya Registrado",
                        JOptionPane.YES_NO_OPTION,
                        JOptionPane.WARNING_MESSAGE
                );
                if (confirmarSobrescritura != JOptionPane.YES_OPTION) {
                    txtCodigoBarras.requestFocusInWindow();
                    return;
                }
            }

            // 2. Control de duplicados por nombre exacto bajo otro código con precio distinto
            Producto conflictoNombre = controlador.buscarConflictoNombreProducto(nombre, codigo);
            boolean sincronizarHermano = false;
            if (conflictoNombre != null) {
                boolean distintoPrecio = Math.abs(conflictoNombre.getPrecioUnitario() - precio) > 0.009;
                if (distintoPrecio) {
                    Object[] opciones = new Object[] {
                        "Unificar precio en ambos ($ " + String.format("%.2f", Double.valueOf(precio)) + ")",
                        "Mantener precios distintos",
                        "Cancelar"
                    };
                    int eleccion = JOptionPane.showOptionDialog(
                            this,
                            String.format(
                                     "Ya existe otro artículo llamado '%s' (Código: %s) con precio $ %.2f,\n"
                                    + "mientras que está guardando este código (%s) a $ %.2f.\n\n"
                                    + "¿Cómo desea proceder para evitar inconsistencias en caja?",
                                    conflictoNombre.getNombre(),
                                    conflictoNombre.getCodigoBarras(),
                                    Double.valueOf(conflictoNombre.getPrecioUnitario()),
                                    codigo,
                                    Double.valueOf(precio)),
                            "Producto Duplicado con Distinto Precio",
                            JOptionPane.DEFAULT_OPTION,
                            JOptionPane.QUESTION_MESSAGE,
                            null,
                            opciones,
                            opciones[0]
                    );
                    if (eleccion == 2 || eleccion == JOptionPane.CLOSED_OPTION) {
                        return;
                    }
                    sincronizarHermano = (eleccion == 0);
                } else {
                    int rtaDup = JOptionPane.showConfirmDialog(
                            this,
                            String.format(
                                    "Ya existe '%s' con el código '%s' al mismo precio ($ %.2f).\n"
                                    + "¿Desea registrar también este segundo código '%s'?",
                                    conflictoNombre.getNombre(),
                                    conflictoNombre.getCodigoBarras(),
                                    Double.valueOf(precio),
                                    codigo),
                            "Nombre ya existente con otro código",
                            JOptionPane.YES_NO_OPTION
                    );
                    if (rtaDup != JOptionPane.YES_OPTION) {
                        return;
                    }
                }
            }

            String rta = controlador.guardarProducto(
                    codigo, nombre, categoria, precio, precioCosto, stock, minimo, esPesable,
                    porcentajeObjetivoEditando);
            if (rta.startsWith("OK:")) {
                if (sincronizarHermano && conflictoNombre != null) {
                    controlador.guardarProducto(
                            conflictoNombre.getCodigoBarras(),
                            conflictoNombre.getNombre(),
                            conflictoNombre.getCategoria(),
                            precio,
                            conflictoNombre.getPrecioCosto(),
                            conflictoNombre.getStockActual(),
                            conflictoNombre.getStockMinimo(),
                            conflictoNombre.esProductoPesable()
                    );
                }
                JOptionPane.showMessageDialog(this, rta, "Producto Guardado", JOptionPane.INFORMATION_MESSAGE);
                limpiarFormulario();
                cargarTablaCatalogo();
            } else {
                JOptionPane.showMessageDialog(this, rta, "Validación", JOptionPane.WARNING_MESSAGE);
            }
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this,
                    "Verifique que el Precio y el Stock sean valores numéricos válidos (ej. 8500.00 y 15.5).",
                    "Formato Numérico Inválido", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void limpiarFormulario() {
        this.codigoEnEdicion = null;
        this.porcentajeObjetivoEditando = null;
        if (lblRecalculoIndividual != null && panelRecalculoIndividual != null) {
            lblRecalculoIndividual.setVisible(false);
            panelRecalculoIndividual.setVisible(false);
        }
        actualizarEstadoBotonEliminar();
        lblModoFormulario.setText("MODO: ALTA DE NUEVO PRODUCTO");
        lblModoFormulario.setBackground(EstiloUI.colorSuperficieExito());
        lblModoFormulario.setForeground(EstiloUI.colorTextoExito());

        txtCodigoBarras.setText("");
        txtNombre.setText("");
        cmbCategoria.setSelectedIndex(0);
        chkEsPesable.setSelected(false);
        lblPrecioDinamico.setText("Precio Venta ($ c/u):");
        lblPrecioDinamico.setForeground(EstiloUI.colorTextoPrincipal());
        lblStockDinamico.setText("Stock Actual (Unid.):");
        txtPrecioCosto.setText("0.00");
        txtPrecio.setText("0.00");
        txtStockInicial.setText("0");
        txtStockMinimo.setText("5");
        actualizarEtiquetaMargenEnVivo();
        tablaProductos.clearSelection();
        txtCodigoBarras.requestFocusInWindow();
    }

    private void actualizarEtiquetaMargenEnVivo() {
        if (lblMargenVivo == null) {
            return;
        }
        try {
            String rawCosto = txtPrecioCosto.getText().trim().replace(",", ".");
            String rawVenta = txtPrecio.getText().trim().replace(",", ".");
            double costo = rawCosto.isEmpty() ? 0.0 : Double.parseDouble(rawCosto);
            double venta = rawVenta.isEmpty() ? 0.0 : Double.parseDouble(rawVenta);
            if (costo <= 0.0 || venta <= 0.0) {
                lblMargenVivo.setForeground(EstiloUI.colorTextoSecundario());
                lblMargenVivo.setText("— (ingrese compra y venta)");
                return;
            }
            double ganancia = venta - costo;
            double pct = (ganancia / costo) * 100.0;
            String signo = ganancia >= 0.0 ? "+" : "-";
            String detalleObj = (porcentajeObjetivoEditando != null
                    && Math.abs(porcentajeObjetivoEditando.doubleValue() - pct) > 0.05)
                    ? String.format(" | Obj. %.1f%%", Double.valueOf(porcentajeObjetivoEditando.doubleValue()))
                    : "";
            lblMargenVivo.setText(signo + String.format("$ %.2f (%+.1f%%%s)",
                    Double.valueOf(Math.abs(ganancia)), Double.valueOf(pct), detalleObj));
            lblMargenVivo.setForeground(pct >= 0.0 ? EstiloUI.colorTextoExito() : EstiloUI.colorTextoPeligro());
        } catch (NumberFormatException ex) {
            lblMargenVivo.setForeground(EstiloUI.colorTextoSecundario());
            lblMargenVivo.setText("—");
        }
    }

    private void cargarTablaCatalogo() {
        listaProductosCache = controlador.obtenerCatalogoProductos();
        aplicarFiltroBusqueda();
    }

    private void aplicarFiltroBusqueda() {
        modeloTabla.setRowCount(0);
        listaProductosVisibles.clear();
        if (listaProductosCache == null) {
            return;
        }
        String filtro = txtBuscarNombre != null ? txtBuscarNombre.getText().trim().toLowerCase() : "";

        for (int i = 0; i < listaProductosCache.size(); i++) {
            Producto p = listaProductosCache.get(i);
            if (!filtro.isEmpty()) {
                String nombreProd = p.getNombre() != null ? p.getNombre().toLowerCase() : "";
                String catProd = p.getCategoria() != null ? p.getCategoria().toLowerCase() : "";
                if (!nombreProd.contains(filtro) && !catProd.contains(filtro)) {
                    continue;
                }
            }
            listaProductosVisibles.add(p);
            String estado = p.tieneStockBajo() ? "REPONER STOCK" : "OK";
            String modalidad = p.esProductoPesable() ? "PESABLE ($/Kg)" : "POR UNIDAD";
            String costoTxt = p.tienePrecioCosto()
                    ? String.format("$ %.2f", Double.valueOf(p.getPrecioCosto()))
                    : "—";
            String margenTxt = p.tienePrecioCosto()
                    ? String.format("%+.1f%%", Double.valueOf(p.getPorcentajeMargenSobreCosto()))
                    : "—";
            modeloTabla.addRow(new Object[] {
                p.getCodigoBarras(),
                p.getNombre(),
                p.getCategoria(),
                costoTxt,
                String.format("$ %.2f", Double.valueOf(p.getPrecioUnitario())),
                margenTxt,
                modalidad,
                p.getStockFormateado(),
                estado
            });
        }
    }
}
