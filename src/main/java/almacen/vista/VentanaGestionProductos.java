package almacen.vista;

import almacen.controlador.ControladorAlmacen;
import almacen.modelo.Producto;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableModel;

/**
 * Vista para "Subir y Gestionar Productos del Almacén" integrada en el CardLayout.
 * Incluye:
 * - Listado exacto y único de clasificaciones/categorías permitidas (sin "por peso" ni "otros").
 * - Barra de búsqueda dinámica en tiempo real por nombre de producto.
 * - Botón y cuadro de diálogo modal para actualización masiva de precios por categoría (%).
 */
public class VentanaGestionProductos extends JPanel {

    /**
     * Listado exacto y único de categorías/clasificaciones permitido.
     */
    public static final String[] CATEGORIAS_PERMITIDAS = new String[] {
        "Almacén", "Carnicería", "Fiambres", "Verdura/Fruta", "Panes", "Heladera",
        "Lácteos", "Galletitas", "Jugos", "Cervezas", "Gaseosas", "otras Bebidas",
        "Limpieza", "Snacks", "Higiene", "Golosinas"
    };

    private final ControladorAlmacen controlador;
    private final VentanaMenuPrincipal navegador;
    private JTextField txtCodigoBarras;
    private JTextField txtNombre;
    private JComboBox<String> cmbCategoria;
    private JCheckBox chkEsPesable;
    private JLabel lblPrecioDinamico;
    private JLabel lblStockDinamico;
    private JTextField txtPrecio;
    private JTextField txtStockInicial;
    private JTextField txtStockMinimo;
    private JTextField txtBuscarNombre;
    private JTable tablaProductos;
    private DefaultTableModel modeloTabla;
    private List<Producto> listaProductosCache;

    public VentanaGestionProductos(ControladorAlmacen controlador, VentanaMenuPrincipal navegador) {
        this.controlador = controlador;
        this.navegador = navegador;
        this.listaProductosCache = new ArrayList<>();
        configurarPanel();
        inicializarComponentes();
        cargarTablaCatalogo();
    }

    private void configurarPanel() {
        setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        setLayout(new BorderLayout(12, 12));
    }

    private void inicializarComponentes() {
        JPanel panelNorte = new JPanel(new BorderLayout());
        panelNorte.setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        panelNorte.setBorder(BorderFactory.createEmptyBorder(10, 16, 4, 16));

        JButton btnRefrescar = new JButton("Actualizar Catálogo SQL");
        btnRefrescar.setFont(EstiloUI.FUENTE_ETIQUETA);

        JPanel banner = EstiloUI.crearBarraEncabezadoSeccion(
                "ALTA/GESTION DE PRODUCTOS",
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

        // Panel Izquierdo: Formulario de Alta / Modificación
        JPanel panelFormulario = new JPanel(new GridLayout(8, 2, 10, 12));
        panelFormulario.setBackground(Color.WHITE);
        panelFormulario.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createEmptyBorder(4, 16, 16, 8),
                BorderFactory.createTitledBorder(
                        BorderFactory.createLineBorder(EstiloUI.COLOR_BOTON_PRIMARIO, 2),
                        " Datos del Producto a Guardar ")
        ));

        txtCodigoBarras = new JTextField(15);
        txtCodigoBarras.setFont(EstiloUI.FUENTE_CAMPO);
        txtNombre = new JTextField(15);
        txtNombre.setFont(EstiloUI.FUENTE_CAMPO);
        cmbCategoria = new JComboBox<>(CATEGORIAS_PERMITIDAS);
        cmbCategoria.setEditable(false);
        cmbCategoria.setFont(EstiloUI.FUENTE_CAMPO);

        chkEsPesable = new JCheckBox("Vender por peso ($/Kg)");
        chkEsPesable.setFont(EstiloUI.FUENTE_ETIQUETA);
        chkEsPesable.setOpaque(false);
        chkEsPesable.setToolTipText("Marque si el producto se vende fraccionado en kilos/gramos ingresando monto en $");

        lblPrecioDinamico = new JLabel("Precio de Venta ($ c/u):");
        lblPrecioDinamico.setFont(EstiloUI.FUENTE_ETIQUETA);

        lblStockDinamico = new JLabel("Stock Actual (Unidades):");
        lblStockDinamico.setFont(EstiloUI.FUENTE_ETIQUETA);

        txtPrecio = new JTextField("0.00");
        txtPrecio.setFont(EstiloUI.FUENTE_CAMPO);
        txtStockInicial = new JTextField("0");
        txtStockInicial.setFont(EstiloUI.FUENTE_CAMPO);
        txtStockMinimo = new JTextField("5");
        txtStockMinimo.setFont(EstiloUI.FUENTE_CAMPO);

        JLabel lblCod = new JLabel("Código de Barras:");
        lblCod.setFont(EstiloUI.FUENTE_ETIQUETA);
        JLabel lblNom = new JLabel("Nombre del Producto:");
        lblNom.setFont(EstiloUI.FUENTE_ETIQUETA);
        JLabel lblCat = new JLabel("Rubro / Categoría:");
        lblCat.setFont(EstiloUI.FUENTE_ETIQUETA);
        JLabel lblModalidad = new JLabel("Modalidad de Venta:");
        lblModalidad.setFont(EstiloUI.FUENTE_ETIQUETA);
        JLabel lblMin = new JLabel("Stock Mínimo Alerta:");
        lblMin.setFont(EstiloUI.FUENTE_ETIQUETA);

        panelFormulario.add(lblCod);
        panelFormulario.add(txtCodigoBarras);
        panelFormulario.add(lblNom);
        panelFormulario.add(txtNombre);
        panelFormulario.add(lblCat);
        panelFormulario.add(cmbCategoria);
        panelFormulario.add(lblModalidad);
        panelFormulario.add(chkEsPesable);
        panelFormulario.add(lblPrecioDinamico);
        panelFormulario.add(txtPrecio);
        panelFormulario.add(lblStockDinamico);
        panelFormulario.add(txtStockInicial);
        panelFormulario.add(lblMin);
        panelFormulario.add(txtStockMinimo);

        JButton btnGuardar = EstiloUI.crearBotonGrande(
                "GUARDAR PRODUCTO",
                "Registra o actualiza en SQL",
                EstiloUI.COLOR_BOTON_EXITO);
        JButton btnLimpiar = EstiloUI.crearBotonGrande(
                "LIMPIAR CAMPOS",
                "Prepara para un alta nueva",
                EstiloUI.COLOR_BOTON_NEUTRO);

        panelFormulario.add(btnGuardar);
        panelFormulario.add(btnLimpiar);

        add(panelFormulario, BorderLayout.WEST);

        // Panel Central: Barra Superior (Buscador en Tiempo Real + Modificar Precios) + Tabla de Productos
        JPanel panelTabla = new JPanel(new BorderLayout(8, 8));
        panelTabla.setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        panelTabla.setBorder(BorderFactory.createEmptyBorder(4, 8, 16, 16));

        JPanel panelHerramientas = new JPanel(new BorderLayout(12, 6));
        panelHerramientas.setBackground(Color.WHITE);
        panelHerramientas.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(190, 205, 225), 2),
                BorderFactory.createEmptyBorder(8, 12, 8, 12)
        ));

        JPanel panelBuscador = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        panelBuscador.setOpaque(false);

        JLabel lblBuscar = new JLabel("🔍 Buscar por nombre:");
        lblBuscar.setFont(EstiloUI.FUENTE_ETIQUETA);
        lblBuscar.setForeground(EstiloUI.COLOR_ENCABEZADO);

        txtBuscarNombre = new JTextField(20);
        txtBuscarNombre.setFont(EstiloUI.FUENTE_CAMPO);
        txtBuscarNombre.setToolTipText("Escriba el nombre o parte del nombre del producto para filtrar en tiempo real");

        panelBuscador.add(lblBuscar);
        panelBuscador.add(txtBuscarNombre);

        JButton btnModificarPrecios = EstiloUI.crearBotonGrande(
                "MODIFICAR PRECIOS",
                "Aumentar o disminuir por categoría (%)",
                EstiloUI.COLOR_BOTON_ADVERTENCIA);
        btnModificarPrecios.setPreferredSize(new Dimension(250, 58));

        panelHerramientas.add(panelBuscador, BorderLayout.WEST);
        panelHerramientas.add(btnModificarPrecios, BorderLayout.EAST);

        panelTabla.add(panelHerramientas, BorderLayout.NORTH);

        String[] cols = new String[] {
            "Código de Barras", "Nombre del Producto", "Categoría",
            "Precio Base ($)", "Modalidad Venta", "Stock Actual", "Estado Stock"
        };
        modeloTabla = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        tablaProductos = new JTable(modeloTabla);
        EstiloUI.configurarTabla(tablaProductos);
        JScrollPane scroll = new JScrollPane(tablaProductos);
        scroll.setBorder(BorderFactory.createTitledBorder(
                " Catálogo Actual (En productos pesables el Precio Base es por 1 Kg y el Stock se expresa en Kilos) "));
        panelTabla.add(scroll, BorderLayout.CENTER);

        add(panelTabla, BorderLayout.CENTER);

        // Eventos
        Runnable actualizarEtiquetasModalidad = () -> {
            if (chkEsPesable.isSelected()) {
                lblPrecioDinamico.setText("Precio por 1 Kg ($/Kg):");
                lblPrecioDinamico.setForeground(EstiloUI.COLOR_BOTON_PRIMARIO);
                lblStockDinamico.setText("Stock Actual (en Kg):");
            } else {
                lblPrecioDinamico.setText("Precio de Venta ($ c/u):");
                lblPrecioDinamico.setForeground(Color.BLACK);
                lblStockDinamico.setText("Stock Actual (Unidades):");
            }
        };

        chkEsPesable.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                actualizarEtiquetasModalidad.run();
            }
        });

        cmbCategoria.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                Object item = cmbCategoria.getSelectedItem();
                String cat = item != null ? item.toString() : "Almacén";
                chkEsPesable.setSelected(Producto.inferirPesablePorCategoria(cat));
                actualizarEtiquetasModalidad.run();
            }
        });

        txtBuscarNombre.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                aplicarFiltroBusqueda();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                aplicarFiltroBusqueda();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                aplicarFiltroBusqueda();
            }
        });


        btnModificarPrecios.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                mostrarDialogoModificarPrecios();
            }
        });

        tablaProductos.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int fila = tablaProductos.getSelectedRow();
                if (fila >= 0) {
                    String cod = modeloTabla.getValueAt(fila, 0).toString();
                    Producto p = controlador.buscarProductoPorCodigo(cod);
                    if (p != null) {
                        txtCodigoBarras.setText(p.getCodigoBarras());
                        txtNombre.setText(p.getNombre());
                        seleccionarCategoriaEnCombo(p.getCategoria());
                        chkEsPesable.setSelected(p.esProductoPesable());
                        actualizarEtiquetasModalidad.run();
                        txtPrecio.setText(String.valueOf(p.getPrecioUnitario()));
                        txtStockInicial.setText(String.valueOf(p.getStockActual()));
                        txtStockMinimo.setText(String.valueOf(p.getStockMinimo()));
                    }
                }
            }
        });

        btnGuardar.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                guardarProductoActual();
            }
        });

        btnLimpiar.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                limpiarFormulario();
            }
        });

        btnRefrescar.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                cargarTablaCatalogo();
            }
        });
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
     * Abre el cuadro de diálogo modal para modificar precios masivamente por categoría.
     */
    private void mostrarDialogoModificarPrecios() {
        Window ventanaPadre = SwingUtilities.getWindowAncestor(this);
        final JDialog dialogo = new JDialog(
                ventanaPadre,
                "Actualización Masiva de Precios por Categoría",
                JDialog.ModalityType.APPLICATION_MODAL
        );
        dialogo.setSize(480, 310);
        dialogo.setResizable(false);
        dialogo.setLocationRelativeTo(this);
        dialogo.setLayout(new BorderLayout(12, 12));
        dialogo.getContentPane().setBackground(EstiloUI.COLOR_FONDO_VENTANA);

        JPanel panelTitulo = new JPanel(new BorderLayout());
        panelTitulo.setBackground(EstiloUI.COLOR_ENCABEZADO);
        panelTitulo.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));
        JLabel lblTit = new JLabel("MODIFICAR PRECIOS POR CATEGORÍA", SwingConstants.CENTER);
        lblTit.setFont(EstiloUI.FUENTE_SUBTITULO);
        lblTit.setForeground(Color.WHITE);
        panelTitulo.add(lblTit, BorderLayout.CENTER);
        dialogo.add(panelTitulo, BorderLayout.NORTH);

        JPanel panelCampos = new JPanel(new GridLayout(3, 2, 10, 14));
        panelCampos.setBackground(Color.WHITE);
        panelCampos.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createEmptyBorder(8, 16, 8, 16),
                BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(new Color(200, 210, 225), 1),
                        BorderFactory.createEmptyBorder(14, 14, 14, 14)
                )
        ));

        JLabel lblCat = new JLabel("1. Categoría:");
        lblCat.setFont(EstiloUI.FUENTE_ETIQUETA);
        final JComboBox<String> cmbCatModal = new JComboBox<>(CATEGORIAS_PERMITIDAS);
        cmbCatModal.setFont(EstiloUI.FUENTE_CAMPO);

        JLabel lblPorc = new JLabel("2. Porcentaje (%):");
        lblPorc.setFont(EstiloUI.FUENTE_ETIQUETA);
        final JTextField txtPorcentajeModal = new JTextField("10.0");
        txtPorcentajeModal.setFont(EstiloUI.FUENTE_CAMPO);

        JLabel lblAccion = new JLabel("3. Tipo de Ajuste:");
        lblAccion.setFont(EstiloUI.FUENTE_ETIQUETA);

        JPanel panelRadios = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        panelRadios.setOpaque(false);
        final JRadioButton rbAumenta = new JRadioButton("Aumenta", true);
        rbAumenta.setFont(EstiloUI.FUENTE_ETIQUETA);
        rbAumenta.setOpaque(false);
        final JRadioButton rbDisminuye = new JRadioButton("Disminuye", false);
        rbDisminuye.setFont(EstiloUI.FUENTE_ETIQUETA);
        rbDisminuye.setOpaque(false);

        ButtonGroup grupoAjuste = new ButtonGroup();
        grupoAjuste.add(rbAumenta);
        grupoAjuste.add(rbDisminuye);
        panelRadios.add(rbAumenta);
        panelRadios.add(rbDisminuye);

        panelCampos.add(lblCat);
        panelCampos.add(cmbCatModal);
        panelCampos.add(lblPorc);
        panelCampos.add(txtPorcentajeModal);
        panelCampos.add(lblAccion);
        panelCampos.add(panelRadios);

        dialogo.add(panelCampos, BorderLayout.CENTER);

        JPanel panelBotones = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 8));
        panelBotones.setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        panelBotones.setBorder(BorderFactory.createEmptyBorder(0, 16, 10, 16));

        JButton btnCancelar = new JButton("Cancelar");
        btnCancelar.setFont(EstiloUI.FUENTE_ETIQUETA);

        JButton btnConfirmar = new JButton("Confirmar y Actualizar");
        btnConfirmar.setFont(EstiloUI.FUENTE_ETIQUETA);
        btnConfirmar.setBackground(EstiloUI.COLOR_BOTON_EXITO);
        btnConfirmar.setForeground(Color.WHITE);
        btnConfirmar.setFocusPainted(false);

        panelBotones.add(btnCancelar);
        panelBotones.add(btnConfirmar);
        dialogo.add(panelBotones, BorderLayout.SOUTH);

        btnCancelar.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                dialogo.dispose();
            }
        });

        btnConfirmar.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                try {
                    String catSeleccionada = cmbCatModal.getSelectedItem() != null
                            ? cmbCatModal.getSelectedItem().toString()
                            : "";
                    double porcentaje = Double.parseDouble(
                            txtPorcentajeModal.getText().trim().replace("%", "").replace(",", "."));
                    boolean esAumento = rbAumenta.isSelected();

                    String respuesta = controlador.actualizarPreciosPorCategoria(
                            catSeleccionada, porcentaje, esAumento);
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
                            "Ingrese un porcentaje numérico válido mayor a 0 (por ejemplo: 10 o 15.5).",
                            "Porcentaje Inválido", JOptionPane.ERROR_MESSAGE);
                }
            }
        });

        dialogo.setVisible(true);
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
            double stock = Double.parseDouble(txtStockInicial.getText().trim().replace(",", "."));
            double minimo = Double.parseDouble(txtStockMinimo.getText().trim().replace(",", "."));
            boolean esPesable = chkEsPesable.isSelected();

            String rta = controlador.guardarProducto(codigo, nombre, categoria, precio, stock, minimo, esPesable);
            if (rta.startsWith("OK:")) {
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
        txtCodigoBarras.setText("");
        txtNombre.setText("");
        cmbCategoria.setSelectedIndex(0);
        chkEsPesable.setSelected(false);
        txtPrecio.setText("0.00");
        txtStockInicial.setText("0");
        txtStockMinimo.setText("5");
        txtCodigoBarras.requestFocusInWindow();
    }

    private void cargarTablaCatalogo() {
        listaProductosCache = controlador.obtenerCatalogoProductos();
        aplicarFiltroBusqueda();
    }

    private void aplicarFiltroBusqueda() {
        modeloTabla.setRowCount(0);
        if (listaProductosCache == null) {
            return;
        }
        String filtro = txtBuscarNombre != null ? txtBuscarNombre.getText().trim().toLowerCase() : "";

        for (int i = 0; i < listaProductosCache.size(); i++) {
            Producto p = listaProductosCache.get(i);
            if (!filtro.isEmpty()) {
                String nombreProd = p.getNombre() != null ? p.getNombre().toLowerCase() : "";
                if (!nombreProd.contains(filtro)) {
                    continue;
                }
            }
            String estado = p.tieneStockBajo() ? "REPONER STOCK" : "OK";
            String modalidad = p.esProductoPesable() ? "PESABLE ($ -> Kg/Gr)" : "POR UNIDAD";
            modeloTabla.addRow(new Object[] {
                p.getCodigoBarras(),
                p.getNombre(),
                p.getCategoria(),
                String.format("$ %.2f", p.getPrecioUnitario()),
                modalidad,
                p.getStockFormateado(),
                estado
            });
        }
    }
}
