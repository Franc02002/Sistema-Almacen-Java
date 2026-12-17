package almacen.vista;

import almacen.controlador.ControladorAlmacen;
import almacen.modelo.ClienteDeudor;
import almacen.modelo.DetalleVenta;
import almacen.modelo.Producto;
import almacen.modelo.ResultadoCobroMP;
import almacen.modelo.Venta;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;
import java.util.regex.Pattern;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.RowFilter;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;

/**
 * Vista de "Nueva Venta" (Punto de Venta con Escáner) integrada dentro del sistema CardLayout.
 * Implementa:
 * <ol>
 *   <li><b>Lógica de Productos por Peso (Kilos/Gramos):</b> Al seleccionar un producto pesable,
 *       abre la ventana emergente ({@link DialogoPesoKilo}) que solicita únicamente el monto total
 *       en pesos ($) que abonará el cliente, delegando a la capa Lógica el cálculo exacto de
 *       kilos y gramos ({@code Monto / Precio por Kilo}).</li>
 *   <li><b>Descuentos Automáticos en Carrito:</b> Aplica un 8% de descuento sobre el subtotal de
 *       productos de la sección Higiene (4 o más unidades) y Galletitas (3 o más unidades).</li>
 *   <li><b>Cobros con Mercado Pago (QR Atendido):</b> Publica el carrito en el QR fijo del mostrador
 *       y ejecuta el Polling en un hilo separado ({@link DialogoCobroQR} con {@code SwingWorker}).
 *       Una vez aprobado, muestra el cartel de éxito ("Cobro Aprobado") y ejecuta la transacción SQL
 *       para guardar el ticket y descontar el stock (incluyendo las fracciones calculadas).</li>
 *   <li><b>Ventas al Contado y al "FIADO":</b> Mantiene el soporte de cuentas corrientes por cliente.</li>
 * </ol>
 */
public class VentanaNuevaVenta extends JPanel {

    private final ControladorAlmacen controlador;
    private final VentanaMenuPrincipal navegador;
    private JTextField txtCodigoBarras;
    private JSpinner spnCantidad;
    private JTable tablaVenta;
    private DefaultTableModel modeloTabla;
    private JLabel lblTotalPagar;
    private JLabel lblCantidadUnidades;
    private JLabel lblEstadoEscaneo;
    private JComboBox<String> cmbMetodoPago;
    private JPanel panelClienteFiado;
    private JComboBox<ClienteDeudor> cmbClienteDeudor;

    public VentanaNuevaVenta(ControladorAlmacen controlador, VentanaMenuPrincipal navegador) {
        this.controlador = controlador;
        this.navegador = navegador;
        configurarPanel();
        inicializarComponentes();
        actualizarVistaVenta();
    }

    private void configurarPanel() {
        setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        setLayout(new BorderLayout(12, 12));
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                enfocarCampoCodigoBarras();
            }
        });
    }

    private void inicializarComponentes() {
        // 1. PANEL SUPERIOR: Barra de Encabezado con Botón "Volver atrás" + Entrada de Escáner
        JPanel panelNorte = new JPanel(new BorderLayout(10, 10));
        panelNorte.setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        panelNorte.setBorder(BorderFactory.createEmptyBorder(10, 16, 4, 16));

        JButton btnIrCuentas = new JButton("Ver Cuentas Corrientes (Fiado)");
        btnIrCuentas.setFont(new Font("SansSerif", Font.BOLD, 14));
        btnIrCuentas.setBackground(EstiloUI.COLOR_BOTON_MORADO);
        btnIrCuentas.setForeground(Color.WHITE);
        btnIrCuentas.setFocusPainted(false);
        btnIrCuentas.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (navegador != null) {
                    navegador.mostrarVista(VentanaMenuPrincipal.VISTA_CUENTAS_CORRIENTES);
                }
            }
        });

        JPanel bannerTitulo = EstiloUI.crearBarraEncabezadoSeccion(
                "CAJA / PUNTO DE VENTA",
                new ActionListener() {
                    @Override
                    public void actionPerformed(ActionEvent e) {
                        if (navegador != null) {
                            navegador.volverAtras();
                        }
                    }
                },
                btnIrCuentas
        );
        panelNorte.add(bannerTitulo, BorderLayout.NORTH);

        JPanel panelEscaner = new JPanel(new FlowLayout(FlowLayout.LEFT, 14, 10));
        panelEscaner.setBackground(Color.WHITE);
        panelEscaner.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createLineBorder(EstiloUI.COLOR_BOTON_PRIMARIO, 2),
                " Entrada de Escáner / Código de Barras (En productos al peso solicitará el monto en $ a llevar) "));

        JLabel lblCod = new JLabel("Código de Barras:");
        lblCod.setFont(EstiloUI.FUENTE_SUBTITULO);
        txtCodigoBarras = new JTextField(18);
        txtCodigoBarras.setFont(new Font("Monospaced", Font.BOLD, 20));
        txtCodigoBarras.setToolTipText("Pase el producto por el lector o digite el código y presione Enter");

        JLabel lblCant = new JLabel("Cant. Unid.:");
        lblCant.setFont(EstiloUI.FUENTE_SUBTITULO);
        spnCantidad = new JSpinner(new SpinnerNumberModel(1, 1, 999, 1));
        spnCantidad.setFont(new Font("SansSerif", Font.BOLD, 18));
        spnCantidad.setPreferredSize(new Dimension(80, 38));

        JButton btnAgregarManual = EstiloUI.crearBotonGrande(
                "AGREGAR AL TICKET ",
                "Suma unidad o pide monto ($) si es por peso",
                EstiloUI.COLOR_BOTON_PRIMARIO);
        btnAgregarManual.setPreferredSize(new Dimension(265, 58));

        JButton btnBuscarCatalogo = EstiloUI.crearBotonGrande(
                "BUSCAR EN CATÁLOGO",
                "Elegir producto de la lista del almacén",
                EstiloUI.COLOR_BOTON_NEUTRO);
        btnBuscarCatalogo.setPreferredSize(new Dimension(235, 58));

        panelEscaner.add(lblCod);
        panelEscaner.add(txtCodigoBarras);
        panelEscaner.add(lblCant);
        panelEscaner.add(spnCantidad);
        panelEscaner.add(btnAgregarManual);
        panelEscaner.add(btnBuscarCatalogo);

        panelNorte.add(panelEscaner, BorderLayout.CENTER);

        lblEstadoEscaneo = new JLabel(
                "Listo para escanear.");
        lblEstadoEscaneo.setFont(new Font("SansSerif", Font.BOLD, 15));
        lblEstadoEscaneo.setForeground(new Color(25, 118, 210));
        panelNorte.add(lblEstadoEscaneo, BorderLayout.SOUTH);

        add(panelNorte, BorderLayout.NORTH);

        // 2. PANEL CENTRAL: Tabla de Productos que conforman la venta actual
        JPanel panelCentro = new JPanel(new BorderLayout(8, 8));
        panelCentro.setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        panelCentro.setBorder(BorderFactory.createEmptyBorder(0, 16, 0, 16));

        String[] columnas = new String[] {
            "N° Renglón", "Código de Barras", "Descripción del Artículo (y Peso / Descuento si aplica)",
            "Cant. / Kilos (Gr)", "Precio Base ($)", "Subtotal ($)"
        };
        modeloTabla = new DefaultTableModel(columnas, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        tablaVenta = new JTable(modeloTabla);
        EstiloUI.configurarTabla(tablaVenta);
        JScrollPane scrollTabla = new JScrollPane(tablaVenta);
        scrollTabla.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createLineBorder(new Color(180, 190, 205), 1),
                " Carrito / Subticket Actual "));
        panelCentro.add(scrollTabla, BorderLayout.CENTER);

        add(panelCentro, BorderLayout.CENTER);

        // 3. PANEL INFERIOR: Medio de Pago (incluyendo MERCADO PAGO QR y FIADO) + Total + Botonera
        JPanel panelSur = new JPanel(new BorderLayout(10, 10));
        panelSur.setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        panelSur.setBorder(BorderFactory.createEmptyBorder(6, 16, 14, 16));

        JPanel panelTotales = new JPanel(new BorderLayout(14, 8));
        panelTotales.setBackground(new Color(232, 245, 233));
        panelTotales.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(EstiloUI.COLOR_BOTON_EXITO, 2),
                BorderFactory.createEmptyBorder(10, 16, 10, 16)
        ));

        JPanel panelIzqTotales = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 4));
        panelIzqTotales.setOpaque(false);

        lblCantidadUnidades = new JLabel("Ítems: 0");
        lblCantidadUnidades.setFont(new Font("SansSerif", Font.BOLD, 17));

        JLabel lblPago = new JLabel("  Medio de Pago:");
        lblPago.setFont(new Font("SansSerif", Font.BOLD, 17));
        cmbMetodoPago = new JComboBox<>(new String[] {
            "EFECTIVO",
            "MERCADO PAGO QR",
            "TARJETA DE DÉBITO/CREDITO",
            "TRANSFERENCIA",
            "FIADO"
        });
        cmbMetodoPago.setFont(new Font("SansSerif", Font.BOLD, 16));

        // Subpanel que se activa cuando el cajero selecciona el medio de pago "FIADO"
        panelClienteFiado = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        panelClienteFiado.setOpaque(false);
        JLabel lblCli = new JLabel("Cliente Deudor:");
        lblCli.setFont(new Font("SansSerif", Font.BOLD, 16));
        lblCli.setForeground(EstiloUI.COLOR_BOTON_PELIGRO);

        cmbClienteDeudor = new JComboBox<>();
        cmbClienteDeudor.setPreferredSize(new Dimension(230, 34));
        cmbClienteDeudor.setFont(new Font("SansSerif", Font.BOLD, 15));

        JButton btnNuevoClienteRapido = new JButton("+ Nuevo Cliente");
        btnNuevoClienteRapido.setFont(new Font("SansSerif", Font.BOLD, 14));
        btnNuevoClienteRapido.setBackground(EstiloUI.COLOR_BOTON_PRIMARIO);
        btnNuevoClienteRapido.setForeground(Color.WHITE);
        btnNuevoClienteRapido.setFocusPainted(false);

        panelClienteFiado.add(lblCli);
        panelClienteFiado.add(cmbClienteDeudor);
        panelClienteFiado.add(btnNuevoClienteRapido);
        panelClienteFiado.setVisible(false);

        panelIzqTotales.add(lblCantidadUnidades);
        panelIzqTotales.add(lblPago);
        panelIzqTotales.add(cmbMetodoPago);
        panelIzqTotales.add(panelClienteFiado);

        lblTotalPagar = new JLabel("TOTAL A COBRAR: $ 0,00");
        lblTotalPagar.setFont(EstiloUI.FUENTE_TOTAL_GIGANTE);
        lblTotalPagar.setForeground(new Color(27, 94, 32));
        lblTotalPagar.setHorizontalAlignment(SwingConstants.RIGHT);

        panelTotales.add(panelIzqTotales, BorderLayout.WEST);
        panelTotales.add(lblTotalPagar, BorderLayout.EAST);
        panelSur.add(panelTotales, BorderLayout.NORTH);

        // Botonera Grande de Opciones Claras (6 botones incluyendo acceso directo a QR Mercado Pago)
        JPanel panelBotonesGrandes = new JPanel(new GridLayout(1, 6, 10, 0));
        panelBotonesGrandes.setBackground(EstiloUI.COLOR_FONDO_VENTANA);

        JButton btnCambiarCant = EstiloUI.crearBotonGrande(
                "MODIFICAR ÍTEM",
                "Cambia unidades o monto ($)",
                EstiloUI.COLOR_BOTON_PRIMARIO);

        JButton btnQuitarItem = EstiloUI.crearBotonGrande(
                "QUITAR PRODUCTO",
                "Elimina el renglón marcado",
                EstiloUI.COLOR_BOTON_ADVERTENCIA);

        JButton btnCancelarVenta = EstiloUI.crearBotonGrande(
                "VACIAR CARRITO",
                "Reinicia el ticket actual",
                EstiloUI.COLOR_BOTON_PELIGRO);

        JButton btnVerUltimosTickets = EstiloUI.crearBotonGrande(
                "HISTORIAL TICKETS",
                "Ver ventas y referencias MP",
                EstiloUI.COLOR_BOTON_NEUTRO);

        JButton btnCobrarQrDirecto = EstiloUI.crearBotonGrande(
                "COBRAR CON QR MP",
                "Envía orden al QR y hace Polling",
                new Color(0, 140, 205));

        JButton btnCobrarVenta = EstiloUI.crearBotonGrande(
                "CONFIRMAR Y COBRAR",
                "Cierra según el medio elegido",
                EstiloUI.COLOR_BOTON_EXITO);

        panelBotonesGrandes.add(btnCambiarCant);
        panelBotonesGrandes.add(btnQuitarItem);
        panelBotonesGrandes.add(btnCancelarVenta);
        panelBotonesGrandes.add(btnVerUltimosTickets);
        panelBotonesGrandes.add(btnCobrarQrDirecto);
        panelBotonesGrandes.add(btnCobrarVenta);

        panelSur.add(panelBotonesGrandes, BorderLayout.CENTER);
        add(panelSur, BorderLayout.SOUTH);

        // =====================================================================
        // EVENTOS
        // =====================================================================
        txtCodigoBarras.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    procesarEscaneoActual();
                }
            }
        });

        btnAgregarManual.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                procesarEscaneoActual();
            }
        });

        btnBuscarCatalogo.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                seleccionarProductoDesdeLista();
            }
        });

        cmbMetodoPago.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                String medio = (String) cmbMetodoPago.getSelectedItem();
                boolean esFiado = "FIADO".equalsIgnoreCase(medio);
                panelClienteFiado.setVisible(esFiado);
                if (esFiado) {
                    recargarComboClientesDeudores();
                    lblTotalPagar.setForeground(EstiloUI.COLOR_BOTON_ADVERTENCIA);
                } else if (medio != null && medio.contains("MERCADO PAGO")) {
                    lblTotalPagar.setForeground(new Color(0, 119, 182));
                } else {
                    lblTotalPagar.setForeground(new Color(27, 94, 32));
                }
                revalidate();
                repaint();
            }
        });

        btnNuevoClienteRapido.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                crearClienteDeudorRapido();
            }
        });

        btnCambiarCant.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                cambiarCantidadOMontoSeleccionado();
            }
        });

        btnQuitarItem.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                quitarRenglonSeleccionado();
            }
        });

        btnCancelarVenta.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                cancelarVentaActual();
            }
        });

        btnVerUltimosTickets.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                mostrarHistorialTicketsEmitidos();
            }
        });

        btnCobrarQrDirecto.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                cmbMetodoPago.setSelectedItem("MERCADO PAGO QR");
                cobrarYFinalizar();
            }
        });

        btnCobrarVenta.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                cobrarYFinalizar();
            }
        });
    }

    public void enfocarCampoCodigoBarras() {
        SwingUtilities.invokeLater(() -> {
            if (txtCodigoBarras != null) {
                txtCodigoBarras.requestFocusInWindow();
            }
        });
    }

    public void alMostrarPanel() {
        recargarComboClientesDeudores();
        actualizarVistaVenta();
        enfocarCampoCodigoBarras();
    }

    private void recargarComboClientesDeudores() {
        cmbClienteDeudor.removeAllItems();
        List<ClienteDeudor> clientes = controlador.obtenerClientesConDeuda();
        for (int i = 0; i < clientes.size(); i++) {
            cmbClienteDeudor.addItem(clientes.get(i));
        }
    }

    private void crearClienteDeudorRapido() {
        JTextField txtNombre = new JTextField(18);
        JTextField txtDni = new JTextField(14);
        JTextField txtTel = new JTextField(14);
        JTextField txtDir = new JTextField(18);

        JPanel panelForm = new JPanel(new GridLayout(4, 2, 8, 8));
        panelForm.add(new JLabel("Nombre y Apellido (*):"));
        panelForm.add(txtNombre);
        panelForm.add(new JLabel("DNI / Documento:"));
        panelForm.add(txtDni);
        panelForm.add(new JLabel("Teléfono / WhatsApp:"));
        panelForm.add(txtTel);
        panelForm.add(new JLabel("Dirección:"));
        panelForm.add(txtDir);

        int op = JOptionPane.showConfirmDialog(this, panelForm,
                "Registrar Nuevo Cliente para Fiado ",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);

        if (op == JOptionPane.OK_OPTION) {
            String rta = controlador.registrarNuevoClienteDeudor(
                    txtNombre.getText(), txtDni.getText(), txtTel.getText(), txtDir.getText());
            if (rta.startsWith("OK:")) {
                recargarComboClientesDeudores();
                if (cmbClienteDeudor.getItemCount() > 0) {
                    String nomBuscado = txtNombre.getText().trim();
                    for (int i = 0; i < cmbClienteDeudor.getItemCount(); i++) {
                        ClienteDeudor c = cmbClienteDeudor.getItemAt(i);
                        if (c.getNombreCompleto().equalsIgnoreCase(nomBuscado)) {
                            cmbClienteDeudor.setSelectedIndex(i);
                            break;
                        }
                    }
                }
                JOptionPane.showMessageDialog(this, rta, "Cliente Registrado", JOptionPane.INFORMATION_MESSAGE);
            } else {
                JOptionPane.showMessageDialog(this, rta, "Atención", JOptionPane.WARNING_MESSAGE);
            }
        }
        enfocarCampoCodigoBarras();
    }

    private void procesarEscaneoActual() {
        String codigo = txtCodigoBarras.getText().trim();
        if (codigo.isEmpty()) {
            lblEstadoEscaneo.setForeground(EstiloUI.COLOR_BOTON_PELIGRO);
            lblEstadoEscaneo.setText("ERROR: Escanee o escriba un código de barras.");
            txtCodigoBarras.setText("");
            enfocarCampoCodigoBarras();
            return;
        }

        Producto prod = controlador.buscarProductoPorCodigo(codigo);
        if (prod == null) {
            String msg = "ERROR: Producto no encontrado para el código [" + codigo + "].";
            lblEstadoEscaneo.setForeground(EstiloUI.COLOR_BOTON_PELIGRO);
            lblEstadoEscaneo.setText(msg);
            JOptionPane.showMessageDialog(this, msg, "Código No Registrado", JOptionPane.WARNING_MESSAGE);
            txtCodigoBarras.setText("");
            enfocarCampoCodigoBarras();
            return;
        }

        String respuesta;
        if (prod.esProductoPesable()) {
            Window ventanaPadre = SwingUtilities.getWindowAncestor(this);
            DialogoPesoKilo modalPesoPorMonto = new DialogoPesoKilo(ventanaPadre, prod, controlador);
            modalPesoPorMonto.setVisible(true);

            if (!modalPesoPorMonto.isConfirmado()) {
                lblEstadoEscaneo.setForeground(EstiloUI.COLOR_BOTON_NEUTRO);
                lblEstadoEscaneo.setText("Ingreso de artículo pesable cancelado. Listo para seguir escaneando.");
                txtCodigoBarras.setText("");
                enfocarCampoCodigoBarras();
                return;
            }
            respuesta = controlador.agregarProductoPesablePorMonto(
                    prod.getCodigoBarras(), modalPesoPorMonto.getMontoConfirmado());
        } else {
            int cantidad = ((Integer) spnCantidad.getValue()).intValue();
            respuesta = controlador.escanearProductoEnVenta(codigo, cantidad);
        }

        if (respuesta != null && respuesta.startsWith("OK:")) {
            lblEstadoEscaneo.setForeground(new Color(46, 125, 50));
            lblEstadoEscaneo.setText(respuesta);
            txtCodigoBarras.setText("");
            spnCantidad.setValue(Integer.valueOf(1));
            actualizarVistaVenta();
        } else {
            String msgError = (respuesta != null && !respuesta.trim().isEmpty())
                    ? respuesta
                    : "ERROR: No se pudo procesar el código de barras.";
            lblEstadoEscaneo.setForeground(EstiloUI.COLOR_BOTON_PELIGRO);
            lblEstadoEscaneo.setText(msgError);
            JOptionPane.showMessageDialog(this, msgError, "Atención al escanear", JOptionPane.WARNING_MESSAGE);
            txtCodigoBarras.setText("");
        }
        enfocarCampoCodigoBarras();
    }

    private void seleccionarProductoDesdeLista() {
        List<Producto> catalogo = controlador.obtenerCatalogoProductos();
        if (catalogo.isEmpty()) {
            JOptionPane.showMessageDialog(this,
                    "El catálogo está vacío. Primero registre productos en la sección 'Subir y Gestionar Productos'.");
            enfocarCampoCodigoBarras();
            return;
        }

        Window ventanaPadre = SwingUtilities.getWindowAncestor(this);
        final JDialog dialogo = new JDialog(
                ventanaPadre,
                "Búsqueda Rápida de Producto en Catálogo",
                JDialog.ModalityType.APPLICATION_MODAL
        );
        dialogo.setSize(820, 520);
        dialogo.setMinimumSize(new Dimension(680, 420));
        dialogo.setLocationRelativeTo(this);
        dialogo.setLayout(new BorderLayout(10, 10));
        dialogo.getContentPane().setBackground(EstiloUI.COLOR_FONDO_VENTANA);

        // Panel superior con buscador en tiempo real por nombre
        JPanel panelBuscador = new JPanel(new BorderLayout(10, 6));
        panelBuscador.setBackground(Color.WHITE);
        panelBuscador.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createEmptyBorder(10, 14, 0, 14),
                BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(EstiloUI.COLOR_BOTON_PRIMARIO, 2),
                        BorderFactory.createEmptyBorder(10, 12, 10, 12)
                )
        ));

        JLabel lblBuscar = new JLabel("Buscar por nombre:");
        lblBuscar.setFont(EstiloUI.FUENTE_SUBTITULO);
        lblBuscar.setForeground(EstiloUI.COLOR_ENCABEZADO);

        final JTextField txtBuscarCatalogo = new JTextField();
        txtBuscarCatalogo.setFont(EstiloUI.FUENTE_CAMPO);
        txtBuscarCatalogo.setToolTipText("Escriba el nombre o parte del nombre del producto para filtrar en tiempo real");

        panelBuscador.add(lblBuscar, BorderLayout.WEST);
        panelBuscador.add(txtBuscarCatalogo, BorderLayout.CENTER);
        dialogo.add(panelBuscador, BorderLayout.NORTH);

        // Tabla de productos del catálogo
        String[] columnasCatalogo = new String[] {
            "Código de Barras", "Nombre del Producto", "Categoría", "Precio ($)", "Stock Actual"
        };
        final DefaultTableModel modeloCatalogo = new DefaultTableModel(columnasCatalogo, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        for (int i = 0; i < catalogo.size(); i++) {
            Producto p = catalogo.get(i);
            String unidadPrecio = p.esProductoPesable() ? " / Kg" : " c/u";
            modeloCatalogo.addRow(new Object[] {
                p.getCodigoBarras(),
                p.getNombre(),
                p.getCategoria(),
                String.format("$ %.2f%s", p.getPrecioUnitario(), unidadPrecio),
                p.getStockFormateado()
            });
        }

        final JTable tablaCatalogo = new JTable(modeloCatalogo);
        EstiloUI.configurarTabla(tablaCatalogo);
        tablaCatalogo.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        final TableRowSorter<DefaultTableModel> sorter = new TableRowSorter<>(modeloCatalogo);
        tablaCatalogo.setRowSorter(sorter);
        if (tablaCatalogo.getRowCount() > 0) {
            tablaCatalogo.setRowSelectionInterval(0, 0);
        }

        JScrollPane scrollCatalogo = new JScrollPane(tablaCatalogo);
        scrollCatalogo.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createEmptyBorder(0, 14, 0, 14),
                BorderFactory.createTitledBorder(
                        BorderFactory.createLineBorder(new Color(180, 190, 205), 1),
                        " Seleccione el producto a agregar a la venta ")
        ));
        dialogo.add(scrollCatalogo, BorderLayout.CENTER);

        // Panel inferior con botones de acción
        JPanel panelBotones = new JPanel(new BorderLayout(10, 0));
        panelBotones.setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        panelBotones.setBorder(BorderFactory.createEmptyBorder(4, 14, 12, 14));

        JLabel lblAyuda = new JLabel("Doble clic o Enter para agregar el producto seleccionado");
        lblAyuda.setFont(new Font("SansSerif", Font.ITALIC, 13));
        lblAyuda.setForeground(Color.DARK_GRAY);

        JPanel panelAcciones = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        panelAcciones.setOpaque(false);

        JButton btnCancelar = new JButton("Cancelar");
        btnCancelar.setFont(EstiloUI.FUENTE_ETIQUETA);
        btnCancelar.setFocusPainted(false);

        JButton btnSeleccionar = new JButton("Agregar a la Venta");
        btnSeleccionar.setFont(EstiloUI.FUENTE_ETIQUETA);
        btnSeleccionar.setBackground(EstiloUI.COLOR_BOTON_EXITO);
        btnSeleccionar.setForeground(Color.WHITE);
        btnSeleccionar.setFocusPainted(false);

        panelAcciones.add(btnCancelar);
        panelAcciones.add(btnSeleccionar);

        panelBotones.add(lblAyuda, BorderLayout.WEST);
        panelBotones.add(panelAcciones, BorderLayout.EAST);
        dialogo.add(panelBotones, BorderLayout.SOUTH);

        final String[] codigoSeleccionado = new String[1];

        Runnable confirmarSeleccion = () -> {
            int filaVista = tablaCatalogo.getSelectedRow();
            if (filaVista < 0 && tablaCatalogo.getRowCount() > 0) {
                filaVista = 0;
            }
            if (filaVista < 0) {
                JOptionPane.showMessageDialog(dialogo,
                        "No hay ningún producto seleccionado para agregar.",
                        "Sin selección", JOptionPane.WARNING_MESSAGE);
                return;
            }
            int filaModelo = tablaCatalogo.convertRowIndexToModel(filaVista);
            Object valCodigo = modeloCatalogo.getValueAt(filaModelo, 0);
            if (valCodigo != null) {
                codigoSeleccionado[0] = valCodigo.toString().trim();
            }
            dialogo.dispose();
        };

        Runnable aplicarFiltroCatalogo = () -> {
            String texto = txtBuscarCatalogo.getText().trim();
            if (texto.isEmpty()) {
                sorter.setRowFilter(null);
            } else {
                sorter.setRowFilter(RowFilter.regexFilter("(?i)" + Pattern.quote(texto), 1));
            }
            if (tablaCatalogo.getRowCount() > 0) {
                tablaCatalogo.setRowSelectionInterval(0, 0);
            }
        };

        txtBuscarCatalogo.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                aplicarFiltroCatalogo.run();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                aplicarFiltroCatalogo.run();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                aplicarFiltroCatalogo.run();
            }
        });

        txtBuscarCatalogo.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    if (tablaCatalogo.getRowCount() > 0) {
                        confirmarSeleccion.run();
                    }
                } else if (e.getKeyCode() == KeyEvent.VK_DOWN && tablaCatalogo.getRowCount() > 0) {
                    tablaCatalogo.requestFocusInWindow();
                    if (tablaCatalogo.getSelectedRow() < 0) {
                        tablaCatalogo.setRowSelectionInterval(0, 0);
                    }
                }
            }
        });

        tablaCatalogo.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && tablaCatalogo.getSelectedRow() >= 0) {
                    confirmarSeleccion.run();
                }
            }
        });

        tablaCatalogo.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    e.consume();
                    confirmarSeleccion.run();
                }
            }
        });

        btnSeleccionar.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                confirmarSeleccion.run();
            }
        });

        btnCancelar.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                dialogo.dispose();
            }
        });

        dialogo.getRootPane().registerKeyboardAction(
                new ActionListener() {
                    @Override
                    public void actionPerformed(ActionEvent e) {
                        dialogo.dispose();
                    }
                },
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
                JComponent.WHEN_IN_FOCUSED_WINDOW
        );

        dialogo.addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) {
                SwingUtilities.invokeLater(() -> txtBuscarCatalogo.requestFocusInWindow());
            }
        });

        dialogo.setVisible(true);

        if (codigoSeleccionado[0] != null && !codigoSeleccionado[0].isEmpty()) {
            txtCodigoBarras.setText(codigoSeleccionado[0]);
            procesarEscaneoActual();
        } else {
            enfocarCampoCodigoBarras();
        }
    }

    private void cambiarCantidadOMontoSeleccionado() {
        int fila = tablaVenta.getSelectedRow();
        if (fila < 0) {
            JOptionPane.showMessageDialog(this, "Seleccione primero un renglón en la tabla de la venta actual.");
            enfocarCampoCodigoBarras();
            return;
        }
        DetalleVenta det = controlador.getVentaEnCurso().getDetalles().get(fila);
        String prompt = det.esItemPorPeso()
                ? "Ingrese el nuevo MONTO EN PESOS ($) que pagará el cliente por '" + det.getNombreProducto() + "':"
                : "Ingrese la nueva cantidad de UNIDADES para '" + det.getNombreProducto() + "':";
        String valorInicial = det.esItemPorPeso()
                ? String.format("%.2f", det.getSubtotal()).replace(",", ".")
                : String.valueOf(det.getCantidad());

        String entrada = JOptionPane.showInputDialog(this, prompt, valorInicial);
        if (entrada != null && !entrada.trim().isEmpty()) {
            try {
                double nuevoValor = Double.parseDouble(entrada.trim().replace("$", "").replace(",", "."));
                String rta = controlador.modificarRenglonVenta(fila, nuevoValor);
                lblEstadoEscaneo.setText(rta);
                actualizarVistaVenta();
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(this, "Ingrese un valor numérico válido.");
            }
        }
        enfocarCampoCodigoBarras();
    }

    private void quitarRenglonSeleccionado() {
        int fila = tablaVenta.getSelectedRow();
        if (fila < 0) {
            JOptionPane.showMessageDialog(this, "Seleccione primero en la tabla el producto que desea quitar.");
            enfocarCampoCodigoBarras();
            return;
        }
        controlador.quitarRenglonDeVenta(fila);
        lblEstadoEscaneo.setText("Producto quitado del subticket actual.");
        actualizarVistaVenta();
        enfocarCampoCodigoBarras();
    }

    private void cancelarVentaActual() {
        if (controlador.getVentaEnCurso().getDetalles().isEmpty()) {
            enfocarCampoCodigoBarras();
            return;
        }
        int confirmar = JOptionPane.showConfirmDialog(
                this,
                "¿Está seguro de vaciar todos los productos escaneados en esta venta?",
                "Confirmar Cancelación",
                JOptionPane.YES_NO_OPTION);
        if (confirmar == JOptionPane.YES_OPTION) {
            controlador.iniciarNuevaVenta();
            lblEstadoEscaneo.setText("Venta reiniciada. Puede comenzar a escanear para un nuevo cliente.");
            actualizarVistaVenta();
        }
        enfocarCampoCodigoBarras();
    }

    private void cobrarYFinalizar() {
        Venta actual = controlador.getVentaEnCurso();
        if (actual.getDetalles().isEmpty()) {
            JOptionPane.showMessageDialog(this, "Escanee al menos un producto antes de cerrar la venta.");
            enfocarCampoCodigoBarras();
            return;
        }

        actual.recalcularTotales();
        String medioPago = (String) cmbMetodoPago.getSelectedItem();
        Integer idClienteSeleccionado = null;

        if ("FIADO".equalsIgnoreCase(medioPago)) {
            ClienteDeudor cli = (ClienteDeudor) cmbClienteDeudor.getSelectedItem();
            if (cli == null) {
                int rta = JOptionPane.showConfirmDialog(this,
                        "Para registrar una venta al FIADO debe asociarla obligatoriamente a un Cliente.\n"
                        + "¿Desea dar de alta un nuevo cliente ahora mismo?",
                        "Cliente Requerido para Fiado",
                        JOptionPane.YES_NO_OPTION);
                if (rta == JOptionPane.YES_OPTION) {
                    crearClienteDeudorRapido();
                    cli = (ClienteDeudor) cmbClienteDeudor.getSelectedItem();
                }
                if (cli == null) {
                    enfocarCampoCodigoBarras();
                    return;
                }
            }
            idClienteSeleccionado = Integer.valueOf(cli.getIdCliente());
        } else if (medioPago != null && medioPago.contains("MERCADO PAGO")) {
            String refExterna = controlador.generarReferenciaExternaMP();
            Window ventanaPadre = SwingUtilities.getWindowAncestor(this);

            DialogoCobroQR dialogoQR = new DialogoCobroQR(
                    ventanaPadre, controlador, refExterna, actual.getMontoTotal());
            dialogoQR.setVisible(true);

            if (!dialogoQR.isCobroAprobado()) {
                lblEstadoEscaneo.setForeground(EstiloUI.COLOR_BOTON_ADVERTENCIA);
                lblEstadoEscaneo.setText("Cobro con QR de Mercado Pago cancelado o no completado. El carrito sigue intacto.");
                enfocarCampoCodigoBarras();
                return;
            }

            ResultadoCobroMP resMP = dialogoQR.getResultadoFinal();
            String detalleAprobacion = (resMP != null && !resMP.getMensajeDetalle().isEmpty())
                    ? resMP.getMensajeDetalle()
                    : ("Referencia: " + refExterna);

            JOptionPane.showMessageDialog(
                    this,
                    "¡Cobro Aprobado!\n\n"
                    + "El pago con QR de Mercado Pago por $ " + String.format("%.2f", actual.getMontoTotal())
                    + " fue acreditado exitosamente.\n"
                    + detalleAprobacion + "\n\n"
                    + "A continuación se guardará el ticket y se descontará el stock en la base de datos.",
                    "Cobro Aprobado",
                    JOptionPane.INFORMATION_MESSAGE
            );

            medioPago = "MERCADO PAGO QR";
        }

        Venta cerrada = controlador.confirmarYFinalizarVenta(medioPago, idClienteSeleccionado);
        if (cerrada != null) {
            mostrarComprobanteTicket(cerrada);
            lblEstadoEscaneo.setForeground(new Color(46, 125, 50));
            lblEstadoEscaneo.setText("Último Ticket N° " + cerrada.getIdVenta() + " (" + cerrada.getMetodoPago()
                    + ") registrado por $" + String.format("%.2f", cerrada.getMontoTotal()) + ".");
            recargarComboClientesDeudores();
            actualizarVistaVenta();
        } else {
            JOptionPane.showMessageDialog(this,
                    "No se pudo completar la transacción SQL (Rollback ejecutado). Verifique el stock disponible.",
                    "Error Transaccional SQL", JOptionPane.ERROR_MESSAGE);
        }
        enfocarCampoCodigoBarras();
    }

    private void mostrarComprobanteTicket(Venta cerrada) {
        StringBuilder ticket = new StringBuilder();
        ticket.append("==================================================================\n");
        ticket.append("          PUNTO DE VENTA — COMPROBANTE DE VENTA N° ").append(cerrada.getIdVenta()).append("\n");
        ticket.append("==================================================================\n");
        ticket.append("Fecha y Hora   : ").append(cerrada.getFechaHora().toString()).append("\n");
        ticket.append("Medio de Pago  : ").append(cerrada.getMetodoPago()).append("\n");
        ticket.append("Estado de Pago : ").append(cerrada.getEstadoPago()).append("\n");
        if (cerrada.getReferenciaExternaMP() != null && !cerrada.getReferenciaExternaMP().isEmpty()) {
            ticket.append("Ref. MercadoPago: ").append(cerrada.getReferenciaExternaMP()).append("\n");
        }
        if (cerrada.getIdCliente() != null) {
            ticket.append("Cliente Deudor : ").append(cerrada.getNombreCliente())
                  .append(" (ID #").append(cerrada.getIdCliente()).append(")\n");
        }
        ticket.append("------------------------------------------------------------------\n");
        ticket.append(String.format("%-13s %-25s %12s %12s\n", "CÓDIGO", "ARTÍCULO", "CANT/PESO", "SUBTOTAL"));
        ticket.append("------------------------------------------------------------------\n");

        List<DetalleVenta> itemsVendidos = cerrada.getDetalles();
        for (int i = 0; i < itemsVendidos.size(); i++) {
            DetalleVenta d = itemsVendidos.get(i);
            String nomCorto = d.getNombreProducto();
            if (nomCorto.length() > 25) {
                nomCorto = nomCorto.substring(0, 25);
            }
            String cantTexto = d.esItemPorPeso()
                    ? String.format("%.3fKg(%dg)", d.getKilosVendidos(), d.getGramosVendidos())
                    : (d.getCantidad() + " u.");
            ticket.append(String.format("%-13s %-25s %12s $%11.2f\n",
                    d.getCodigoBarras(), nomCorto, cantTexto, d.getSubtotal()));
            if (d.tieneDescuentoAplicado()) {
                ticket.append(String.format("   -> Descuento %.0f%% (%s): -$%.2f aplicado en subtotal\n",
                        d.getPorcentajeDescuento(), d.getCategoria(), d.getMontoDescuento()));
            }
        }
        ticket.append("------------------------------------------------------------------\n");
        ticket.append(String.format("MONTO TOTAL DEL TICKET : $ %.2f\n", cerrada.getMontoTotal()));
        if ("PENDIENTE_PAGO".equals(cerrada.getEstadoPago())) {
            ticket.append(String.format("SALDO PENDIENTE (FIADO): $ %.2f\n", cerrada.getSaldoPendiente()));
            ticket.append("(El ticket quedó registrado como PENDIENTE DE PAGO en Cuenta Corriente)\n");
        } else {
            ticket.append("ESTADO: COBRADO Y STOCK DESCONTADO TRANSACCIONALMENTE\n");
        }
        ticket.append("==================================================================\n");

        JTextArea areaTicket = new JTextArea(ticket.toString(), 20, 66);
        areaTicket.setEditable(false);
        areaTicket.setFont(new Font("Monospaced", Font.PLAIN, 13));
        JOptionPane.showMessageDialog(this, new JScrollPane(areaTicket),
                "Venta N° " + cerrada.getIdVenta() + " Registrada (" + cerrada.getMetodoPago() + ")",
                JOptionPane.INFORMATION_MESSAGE);
    }

    private void mostrarHistorialTicketsEmitidos() {
        List<Venta> ultimas = controlador.obtenerUltimasVentas(20);
        if (ultimas.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Aún no hay ventas registradas en la base de datos.");
            enfocarCampoCodigoBarras();
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ultimas.size(); i++) {
            Venta v = ultimas.get(i);
            sb.append("TICKET #").append(v.getIdVenta())
              .append(" | Fecha: ").append(v.getFechaHora())
              .append(" | Medio: ").append(v.getMetodoPago())
              .append(" | Estado: ").append(v.getEstadoPago());
            if (v.getReferenciaExternaMP() != null && !v.getReferenciaExternaMP().isEmpty()) {
                sb.append(" [Ref MP: ").append(v.getReferenciaExternaMP()).append("]");
            }
            if (v.getNombreCliente() != null && !v.getNombreCliente().isEmpty()) {
                sb.append(" (Cliente: ").append(v.getNombreCliente()).append(")");
            }
            sb.append(" | Total: $").append(String.format("%.2f", v.getMontoTotal()));
            if (v.getSaldoPendiente() > 0) {
                sb.append(" [Saldo Pendiente: $").append(String.format("%.2f", v.getSaldoPendiente())).append("]");
            }
            sb.append("\n");

            List<DetalleVenta> dets = v.getDetalles();
            for (int j = 0; j < dets.size(); j++) {
                DetalleVenta d = dets.get(j);
                String cantInfo = d.esItemPorPeso()
                        ? String.format("%.3f Kg / %d gr ($%.2f /Kg)",
                                d.getKilosVendidos(), d.getGramosVendidos(), d.getPrecioUnitarioHistorico())
                        : (d.getCantidad() + " u. ($" + String.format("%.2f", d.getPrecioUnitarioHistorico()) + " c/u)");
                sb.append("   -> [").append(d.getCodigoBarras()).append("] ")
                  .append(d.getNombreProducto()).append(" | ").append(cantInfo)
                  .append(" = $").append(String.format("%.2f", d.getSubtotal())).append("\n");
            }
            sb.append("--------------------------------------------------------------------------------\n");
        }
        JTextArea area = new JTextArea(sb.toString(), 22, 76);
        area.setEditable(false);
        area.setFont(new Font("Monospaced", Font.PLAIN, 13));
        JOptionPane.showMessageDialog(this, new JScrollPane(area),
                "Historial de Tickets Emitidos y Cobros QR",
                JOptionPane.INFORMATION_MESSAGE);
        enfocarCampoCodigoBarras();
    }

    private void actualizarVistaVenta() {
        modeloTabla.setRowCount(0);
        Venta actual = controlador.getVentaEnCurso();
        List<DetalleVenta> items = actual.getDetalles();

        for (int i = 0; i < items.size(); i++) {
            DetalleVenta d = items.get(i);
            String cantOPeso;
            String precioBaseTxt;
            String descripcionArticulo = d.getNombreProducto();

            if (d.esItemPorPeso()) {
                cantOPeso = String.format("%.3f Kg (%d gr)", d.getKilosVendidos(), d.getGramosVendidos());
                precioBaseTxt = String.format("$ %.2f / Kg", d.getPrecioUnitarioHistorico());
            } else {
                cantOPeso = d.getCantidad() + " u.";
                precioBaseTxt = String.format("$ %.2f c/u", d.getPrecioUnitarioHistorico());
                if (d.tieneDescuentoAplicado()) {
                    descripcionArticulo = String.format("%s [Dto. %.0f%%: -$ %.2f]",
                            d.getNombreProducto(), d.getPorcentajeDescuento(), d.getMontoDescuento());
                }
            }

            Object[] fila = new Object[] {
                    Integer.valueOf(i + 1),
                    d.getCodigoBarras(),
                    descripcionArticulo,
                    cantOPeso,
                    precioBaseTxt,
                    String.format("$ %.2f", d.getSubtotal())
            };
            modeloTabla.addRow(fila);
        }

        lblCantidadUnidades.setText("Renglones: " + items.size() + " (" + actual.getCantidadItems() + " ítems)");
        lblTotalPagar.setText(String.format("TOTAL: $ %.2f", actual.getMontoTotal()));
    }
}
