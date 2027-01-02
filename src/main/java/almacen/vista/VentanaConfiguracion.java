package almacen.vista;

import almacen.conexion.ConexionBD;
import almacen.controlador.ControladorAlmacen;
import almacen.modelo.ConfiguracionNegocio;
import almacen.modelo.ModoRedondeoPrecio;
import almacen.modelo.PromocionCategoria;
import almacen.util.MonedaUtil;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.io.File;
import java.math.BigDecimal;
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
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;

/**
 * Vista de Configuración Integral del Comercio (exclusiva para rol ADMIN):
 * - Pestaña 1: Datos del negocio, formato de ticket (58/80mm), tema FlatLaf y política de caja.
 * - Pestaña 2: Promociones automáticas configurables por categoría.
 * - Pestaña 3: Credenciales de Mercado Pago QR y carpeta de backup externo.
 */
public class VentanaConfiguracion extends JPanel {

    private final ControladorAlmacen controlador;
    private final VentanaMenuPrincipal navegador;

    // Tab 1: Negocio y Ticket
    private JTextField txtNombreNegocio;
    private JTextField txtDireccion;
    private JTextField txtTelefono;
    private JTextField txtCuit;
    private JTextField txtLeyendaPie;
    private JTextField txtContactoSoporte;
    private JComboBox<String> cmbAnchoTicket;
    private JComboBox<String> cmbTemaUi;
    private JComboBox<ModoRedondeoPrecio> cmbModoRedondeo;
    private JCheckBox chkRequerirCajaAbierta;

    // Tab 2: Promociones
    private JCheckBox chkPromosActivas;
    private JTable tablaPromos;
    private DefaultTableModel modeloPromos;
    private final List<PromocionCategoria> promosCargadas = new ArrayList<>();
    private JTextField txtPromoCategoria;
    private JSpinner spnPromoMinimo;
    private JTextField txtPromoPorcentaje;
    private JCheckBox chkPromoActiva;
    private int idPromoEditando = 0;

    // Tab 3: Mercado Pago y Backups
    private JPasswordField txtMpToken;
    private JTextField txtMpUserId;
    private JTextField txtMpPosId;
    private JCheckBox chkMpSimulacion;
    private JTextField txtRutaBackupExterno;
    private JLabel lblRutaBdActual;

    public VentanaConfiguracion(ControladorAlmacen controlador, VentanaMenuPrincipal navegador) {
        this.controlador = controlador;
        this.navegador = navegador;
        inicializarUI();
    }

    public void alMostrarPanel() {
        cargarDatosDesdeControlador();
    }

    private void inicializarUI() {
        setLayout(new BorderLayout(10, 10));
        setBackground(EstiloUI.COLOR_FONDO_VENTANA);

        JButton btnGuardarTodo = new JButton("GUARDAR CONFIGURACIÓN");
        btnGuardarTodo.setFont(new Font("SansSerif", Font.BOLD, 14));
        btnGuardarTodo.setBackground(EstiloUI.COLOR_BOTON_EXITO);
        btnGuardarTodo.setForeground(Color.WHITE);
        btnGuardarTodo.setFocusPainted(false);
        btnGuardarTodo.addActionListener(e -> guardarConfiguracionGeneral());

        JPanel banner = EstiloUI.crearBarraEncabezadoSeccion(
                "CONFIGURACIÓN DEL SISTEMA",
                e -> {
                    if (navegador != null) {
                        navegador.volverAtras();
                    }
                },
                btnGuardarTodo);
        add(banner, BorderLayout.NORTH);

        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(EstiloUI.FUENTE_SUBTITULO);
        tabs.setBorder(BorderFactory.createEmptyBorder(4, 12, 10, 12));

        tabs.addTab("1. Comercio, Ticket y Apariencia", construirTabNegocio());
        tabs.addTab("2. Promociones por Categoría", construirTabPromociones());
        tabs.addTab("3. Mercado Pago y Backups", construirTabMpYBackups());

        add(tabs, BorderLayout.CENTER);
    }

    private JPanel construirTabNegocio() {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBackground(Color.WHITE);
        p.setBorder(BorderFactory.createEmptyBorder(16, 20, 16, 20));

        txtNombreNegocio = crearCampoTexto();
        txtDireccion = crearCampoTexto();
        txtTelefono = crearCampoTexto();
        txtCuit = crearCampoTexto();
        txtLeyendaPie = crearCampoTexto();
        txtContactoSoporte = crearCampoTexto();
        cmbAnchoTicket = new JComboBox<>(new String[] { "80 mm (Estándar)", "58 mm (Compacto)" });
        cmbAnchoTicket.setFont(EstiloUI.FUENTE_CAMPO);
        cmbTemaUi = new JComboBox<>(new String[] { ConfiguracionNegocio.TEMA_CLARO, ConfiguracionNegocio.TEMA_OSCURO });
        cmbTemaUi.setFont(EstiloUI.FUENTE_CAMPO);
        cmbModoRedondeo = new JComboBox<>(ModoRedondeoPrecio.values());
        cmbModoRedondeo.setFont(EstiloUI.FUENTE_CAMPO);
        chkRequerirCajaAbierta = new JCheckBox("Avisar / exigir apertura de caja antes de registrar ventas");
        chkRequerirCajaAbierta.setOpaque(false);
        chkRequerirCajaAbierta.setFont(EstiloUI.FUENTE_ETIQUETA);

        int fila = 0;
        agregarFila(p, fila++, "Nombre del Comercio:", txtNombreNegocio);
        agregarFila(p, fila++, "Dirección (para ticket):", txtDireccion);
        agregarFila(p, fila++, "Teléfono (para ticket):", txtTelefono);
        agregarFila(p, fila++, "CUIT / Identificación:", txtCuit);
        agregarFila(p, fila++, "Leyenda al pie del ticket:", txtLeyendaPie);
        agregarFila(p, fila++, "Texto de soporte (pie menú):", txtContactoSoporte);
        agregarFila(p, fila++, "Ancho de impresora térmica:", cmbAnchoTicket);
        agregarFila(p, fila++, "Tema visual (FlatLaf):", cmbTemaUi);
        agregarFila(p, fila++, "Redondeo comercial por defecto:", cmbModoRedondeo);

        GridBagConstraints gbcChk = new GridBagConstraints();
        gbcChk.gridx = 1;
        gbcChk.gridy = fila++;
        gbcChk.anchor = GridBagConstraints.WEST;
        gbcChk.insets = new Insets(10, 6, 6, 6);
        p.add(chkRequerirCajaAbierta, gbcChk);

        GridBagConstraints gbcPush = new GridBagConstraints();
        gbcPush.gridx = 0;
        gbcPush.gridy = fila;
        gbcPush.weighty = 1.0;
        p.add(new JPanel() {
            {
                setOpaque(false);
            }
        }, gbcPush);

        return p;
    }

    private JPanel construirTabPromociones() {
        JPanel p = new JPanel(new BorderLayout(10, 10));
        p.setBackground(Color.WHITE);
        p.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));

        JPanel panelTop = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        panelTop.setOpaque(false);
        chkPromosActivas = new JCheckBox("Activar aplicación automática de promociones por cantidad/categoría");
        chkPromosActivas.setFont(EstiloUI.FUENTE_SUBTITULO);
        chkPromosActivas.setOpaque(false);
        panelTop.add(chkPromosActivas);
        p.add(panelTop, BorderLayout.NORTH);

        String[] cols = new String[] { "ID", "Categoría", "Cant. Mínima", "Descuento (%)", "Estado" };
        modeloPromos = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        tablaPromos = EstiloUI.crearTabla(modeloPromos);
        EstiloUI.configurarTabla(tablaPromos);
        tablaPromos.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        tablaPromos.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                cargarPromoSeleccionada();
            }
        });
        p.add(new JScrollPane(tablaPromos), BorderLayout.CENTER);

        JPanel panelEditor = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        panelEditor.setBackground(new Color(246, 249, 252));
        panelEditor.setBorder(BorderFactory.createTitledBorder(" Alta / Edición de Regla Promocional "));

        txtPromoCategoria = new JTextField(14);
        txtPromoCategoria.setFont(EstiloUI.FUENTE_CAMPO);
        spnPromoMinimo = new JSpinner(new SpinnerNumberModel(3, 1, 999, 1));
        spnPromoMinimo.setFont(EstiloUI.FUENTE_CAMPO);
        spnPromoMinimo.setPreferredSize(new Dimension(70, 30));
        txtPromoPorcentaje = new JTextField("8.00", 6);
        txtPromoPorcentaje.setFont(EstiloUI.FUENTE_CAMPO);
        chkPromoActiva = new JCheckBox("Activa", true);
        chkPromoActiva.setOpaque(false);
        chkPromoActiva.setFont(EstiloUI.FUENTE_ETIQUETA);

        JButton btnGuardarPromo = new JButton("Guardar Regla");
        btnGuardarPromo.setFont(EstiloUI.FUENTE_ETIQUETA);
        btnGuardarPromo.setBackground(EstiloUI.COLOR_BOTON_PRIMARIO);
        btnGuardarPromo.setForeground(Color.WHITE);
        btnGuardarPromo.addActionListener(e -> guardarReglaPromo());

        JButton btnNuevaPromo = new JButton("Nueva");
        btnNuevaPromo.setFont(EstiloUI.FUENTE_ETIQUETA);
        btnNuevaPromo.addActionListener(e -> limpiarFormPromo());

        JButton btnEliminarPromo = new JButton("Eliminar");
        btnEliminarPromo.setFont(EstiloUI.FUENTE_ETIQUETA);
        btnEliminarPromo.setBackground(EstiloUI.COLOR_BOTON_PELIGRO);
        btnEliminarPromo.setForeground(Color.WHITE);
        btnEliminarPromo.addActionListener(e -> eliminarReglaPromo());

        panelEditor.add(new JLabel("Categoría:"));
        panelEditor.add(txtPromoCategoria);
        panelEditor.add(new JLabel("Mín. u.:"));
        panelEditor.add(spnPromoMinimo);
        panelEditor.add(new JLabel("Dto %:"));
        panelEditor.add(txtPromoPorcentaje);
        panelEditor.add(chkPromoActiva);
        panelEditor.add(btnGuardarPromo);
        panelEditor.add(btnNuevaPromo);
        panelEditor.add(btnEliminarPromo);

        p.add(panelEditor, BorderLayout.SOUTH);
        return p;
    }

    private JPanel construirTabMpYBackups() {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBackground(Color.WHITE);
        p.setBorder(BorderFactory.createEmptyBorder(16, 20, 16, 20));

        txtMpToken = new JPasswordField(28);
        txtMpToken.setFont(EstiloUI.FUENTE_CAMPO);
        txtMpToken.setPreferredSize(new Dimension(320, 32));
        final char echoOriginal = txtMpToken.getEchoChar();

        JCheckBox chkVerToken = new JCheckBox("Mostrar token");
        chkVerToken.setOpaque(false);
        chkVerToken.addActionListener(e -> txtMpToken.setEchoChar(chkVerToken.isSelected() ? (char) 0 : echoOriginal));

        JPanel panelToken = new JPanel(new BorderLayout(8, 0));
        panelToken.setOpaque(false);
        panelToken.add(txtMpToken, BorderLayout.CENTER);
        panelToken.add(chkVerToken, BorderLayout.EAST);

        txtMpUserId = crearCampoTexto();
        txtMpPosId = crearCampoTexto();
        chkMpSimulacion = new JCheckBox("Activar Modo Simulación Local (solo para pruebas sin cobro real)");
        chkMpSimulacion.setOpaque(false);
        chkMpSimulacion.setFont(EstiloUI.FUENTE_ETIQUETA);

        txtRutaBackupExterno = crearCampoTexto();
        JButton btnElegirCarpeta = new JButton("Examinar...");
        btnElegirCarpeta.setFont(EstiloUI.FUENTE_ETIQUETA);
        btnElegirCarpeta.addActionListener(e -> seleccionarCarpetaBackup());

        JPanel panelBackupRuta = new JPanel(new BorderLayout(8, 0));
        panelBackupRuta.setOpaque(false);
        panelBackupRuta.add(txtRutaBackupExterno, BorderLayout.CENTER);
        panelBackupRuta.add(btnElegirCarpeta, BorderLayout.EAST);

        lblRutaBdActual = new JLabel(ConexionBD.getRutaCarpetaDatos());
        lblRutaBdActual.setFont(new Font("Monospaced", Font.PLAIN, 13));

        JButton btnBackupAhora = new JButton("EJECUTAR BACKUP AHORA");
        btnBackupAhora.setFont(EstiloUI.FUENTE_ETIQUETA);
        btnBackupAhora.setBackground(EstiloUI.COLOR_BOTON_PRIMARIO);
        btnBackupAhora.setForeground(Color.WHITE);
        btnBackupAhora.addActionListener(e -> {
            guardarConfiguracionGeneral();
            File f = controlador.ejecutarBackupAhora();
            if (f != null && f.exists()) {
                JOptionPane.showMessageDialog(this,
                        "Respaldo generado correctamente en:\n" + f.getAbsolutePath()
                                + (txtRutaBackupExterno.getText().trim().isEmpty()
                                        ? ""
                                        : ("\n\nRéplica externa configurada en:\n" + txtRutaBackupExterno.getText().trim())),
                        "Backup Completado", JOptionPane.INFORMATION_MESSAGE);
            } else {
                JOptionPane.showMessageDialog(this,
                        "No se pudo generar el backup en este motor o ubicación.",
                        "Aviso de Backup", JOptionPane.WARNING_MESSAGE);
            }
        });

        JButton btnRestaurarBackup = new JButton("CARGAR / RESTAURAR BACKUP...");
        btnRestaurarBackup.setFont(EstiloUI.FUENTE_ETIQUETA);
        btnRestaurarBackup.setBackground(EstiloUI.COLOR_BOTON_ADVERTENCIA);
        btnRestaurarBackup.setForeground(Color.WHITE);
        btnRestaurarBackup.addActionListener(e -> dialogoRestaurarBackup());

        JPanel panelBotonesBackup = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        panelBotonesBackup.setOpaque(false);
        panelBotonesBackup.add(btnBackupAhora);
        panelBotonesBackup.add(btnRestaurarBackup);

        int fila = 0;
        agregarFila(p, fila++, "Mercado Pago Access Token:", panelToken);
        agregarFila(p, fila++, "Mercado Pago User ID:", txtMpUserId);
        agregarFila(p, fila++, "Mercado Pago External POS ID:", txtMpPosId);

        GridBagConstraints gbcSim = new GridBagConstraints();
        gbcSim.gridx = 1;
        gbcSim.gridy = fila++;
        gbcSim.anchor = GridBagConstraints.WEST;
        gbcSim.insets = new Insets(6, 6, 14, 6);
        p.add(chkMpSimulacion, gbcSim);

        agregarFila(p, fila++, "Carpeta de datos SQLite actual:", lblRutaBdActual);
        agregarFila(p, fila++, "Carpeta de Backup Externo (Drive/USB):", panelBackupRuta);

        GridBagConstraints gbcBtn = new GridBagConstraints();
        gbcBtn.gridx = 1;
        gbcBtn.gridy = fila++;
        gbcBtn.anchor = GridBagConstraints.WEST;
        gbcBtn.insets = new Insets(12, 6, 6, 6);
        p.add(panelBotonesBackup, gbcBtn);

        GridBagConstraints gbcPush = new GridBagConstraints();
        gbcPush.gridx = 0;
        gbcPush.gridy = fila;
        gbcPush.weighty = 1.0;
        p.add(new JPanel() {
            {
                setOpaque(false);
            }
        }, gbcPush);

        return p;
    }

    private JTextField crearCampoTexto() {
        JTextField txt = new JTextField(28);
        txt.setFont(EstiloUI.FUENTE_CAMPO);
        txt.setPreferredSize(new Dimension(320, 32));
        return txt;
    }

    private void agregarFila(JPanel panel, int fila, String etiqueta, java.awt.Component comp) {
        GridBagConstraints gbcLbl = new GridBagConstraints();
        gbcLbl.gridx = 0;
        gbcLbl.gridy = fila;
        gbcLbl.anchor = GridBagConstraints.EAST;
        gbcLbl.insets = new Insets(6, 6, 6, 10);
        JLabel lbl = new JLabel(etiqueta);
        lbl.setFont(EstiloUI.FUENTE_ETIQUETA);
        panel.add(lbl, gbcLbl);

        GridBagConstraints gbcComp = new GridBagConstraints();
        gbcComp.gridx = 1;
        gbcComp.gridy = fila;
        gbcComp.weightx = 1.0;
        gbcComp.fill = GridBagConstraints.HORIZONTAL;
        gbcComp.insets = new Insets(6, 6, 6, 6);
        panel.add(comp, gbcComp);
    }

    private void cargarDatosDesdeControlador() {
        ConfiguracionNegocio cfg = controlador.recargarConfiguracionNegocio();
        txtNombreNegocio.setText(cfg.getNombreNegocio());
        txtDireccion.setText(cfg.getDireccion());
        txtTelefono.setText(cfg.getTelefono());
        txtCuit.setText(cfg.getCuit());
        txtLeyendaPie.setText(cfg.getLeyendaPieTicket());
        txtContactoSoporte.setText(cfg.getContactoSoporte());
        cmbAnchoTicket.setSelectedIndex(cfg.getAnchoTicketMm() == 58 ? 1 : 0);
        cmbTemaUi.setSelectedItem(cfg.getTemaUi());
        cmbModoRedondeo.setSelectedItem(cfg.getModoRedondeoDefecto());
        chkRequerirCajaAbierta.setSelected(cfg.isRequerirCajaAbierta());

        chkPromosActivas.setSelected(cfg.isPromosActivas());
        recargarTablaPromos();

        txtMpToken.setText(cfg.getMpAccessToken());
        txtMpUserId.setText(cfg.getMpUserId());
        txtMpPosId.setText(cfg.getMpExternalPosId());
        chkMpSimulacion.setSelected(cfg.isMpModoSimulacion());
        txtRutaBackupExterno.setText(cfg.getRutaBackupExterno());
        lblRutaBdActual.setText(ConexionBD.getRutaCarpetaDatos());
    }

    private void guardarConfiguracionGeneral() {
        ConfiguracionNegocio cfg = new ConfiguracionNegocio();
        cfg.setNombreNegocio(txtNombreNegocio.getText());
        cfg.setDireccion(txtDireccion.getText());
        cfg.setTelefono(txtTelefono.getText());
        cfg.setCuit(txtCuit.getText());
        cfg.setLeyendaPieTicket(txtLeyendaPie.getText());
        cfg.setContactoSoporte(txtContactoSoporte.getText());
        cfg.setAnchoTicketMm(cmbAnchoTicket.getSelectedIndex() == 1 ? 58 : 80);
        cfg.setTemaUi((String) cmbTemaUi.getSelectedItem());
        cfg.setModoRedondeoDefecto((ModoRedondeoPrecio) cmbModoRedondeo.getSelectedItem());
        cfg.setRequerirCajaAbierta(chkRequerirCajaAbierta.isSelected());
        cfg.setPromosActivas(chkPromosActivas.isSelected());
        cfg.setMpAccessToken(new String(txtMpToken.getPassword()));
        cfg.setMpUserId(txtMpUserId.getText());
        cfg.setMpExternalPosId(txtMpPosId.getText());
        cfg.setMpModoSimulacion(chkMpSimulacion.isSelected());
        cfg.setRutaBackupExterno(txtRutaBackupExterno.getText());

        String rta = controlador.guardarConfiguracionNegocio(cfg);
        if (rta.startsWith("OK:")) {
            EstiloUI.refrescarTemaVentanasAbiertas(cfg.getTemaUi());
            if (navegador != null) {
                navegador.actualizarEncabezadoYEstado();
            }
            JOptionPane.showMessageDialog(this, rta, "Configuración Guardada", JOptionPane.INFORMATION_MESSAGE);
        } else {
            JOptionPane.showMessageDialog(this, rta, "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void recargarTablaPromos() {
        promosCargadas.clear();
        promosCargadas.addAll(controlador.listarPromociones());
        modeloPromos.setRowCount(0);
        for (PromocionCategoria pr : promosCargadas) {
            modeloPromos.addRow(new Object[] {
                Integer.valueOf(pr.getIdPromocion()),
                pr.getCategoria(),
                Integer.valueOf(pr.getCantidadMinima()),
                String.format("%.2f%%", Double.valueOf(pr.getPorcentajeDescuento())),
                pr.isActiva() ? "ACTIVA" : "INACTIVA"
            });
        }
        limpiarFormPromo();
    }

    private void cargarPromoSeleccionada() {
        int row = tablaPromos.getSelectedRow();
        if (row < 0 || row >= promosCargadas.size()) {
            return;
        }
        PromocionCategoria pr = promosCargadas.get(row);
        idPromoEditando = pr.getIdPromocion();
        txtPromoCategoria.setText(pr.getCategoria());
        spnPromoMinimo.setValue(Integer.valueOf(pr.getCantidadMinima()));
        txtPromoPorcentaje.setText(pr.getPorcentajeDescuentoDecimal().toPlainString());
        chkPromoActiva.setSelected(pr.isActiva());
    }

    private void limpiarFormPromo() {
        idPromoEditando = 0;
        txtPromoCategoria.setText("");
        spnPromoMinimo.setValue(Integer.valueOf(3));
        txtPromoPorcentaje.setText("8.00");
        chkPromoActiva.setSelected(true);
        tablaPromos.clearSelection();
    }

    private void guardarReglaPromo() {
        try {
            BigDecimal pct = MonedaUtil.redondearMoneda(
                    Double.parseDouble(txtPromoPorcentaje.getText().trim().replace(",", ".")));
            int min = ((Number) spnPromoMinimo.getValue()).intValue();
            PromocionCategoria pr = new PromocionCategoria(
                    idPromoEditando,
                    txtPromoCategoria.getText().trim(),
                    min,
                    pct,
                    chkPromoActiva.isSelected());
            String rta = controlador.guardarPromocion(pr);
            JOptionPane.showMessageDialog(this, rta);
            if (rta.startsWith("OK:")) {
                recargarTablaPromos();
            }
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this, "Ingrese un porcentaje numérico válido.");
        }
    }

    private void eliminarReglaPromo() {
        if (idPromoEditando <= 0) {
            JOptionPane.showMessageDialog(this, "Seleccione primero la promoción que desea eliminar.");
            return;
        }
        int conf = JOptionPane.showConfirmDialog(this,
                "¿Eliminar la promoción seleccionada?", "Confirmar Eliminación", JOptionPane.YES_NO_OPTION);
        if (conf == JOptionPane.YES_OPTION) {
            String rta = controlador.eliminarPromocion(idPromoEditando);
            JOptionPane.showMessageDialog(this, rta);
            if (rta.startsWith("OK:")) {
                recargarTablaPromos();
            }
        }
    }

    private void seleccionarCarpetaBackup() {
        JFileChooser fc = new JFileChooser();
        fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        fc.setDialogTitle("Seleccionar carpeta de respaldo externo");
        if (!txtRutaBackupExterno.getText().trim().isEmpty()) {
            fc.setCurrentDirectory(new File(txtRutaBackupExterno.getText().trim()));
        }
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            txtRutaBackupExterno.setText(fc.getSelectedFile().getAbsolutePath());
        }
    }

    private void dialogoRestaurarBackup() {
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("Seleccionar archivo de Backup compatible (.db)");
        fc.setFileFilter(new FileNameExtensionFilter("Backups de Base de Datos SQLite (*.db)", "db"));
        fc.setAcceptAllFileFilterUsed(false);

        File dirBackupsLocal = new File(ConexionBD.getRutaCarpetaDatos(), "backups");
        if (dirBackupsLocal.exists() && dirBackupsLocal.isDirectory()) {
            fc.setCurrentDirectory(dirBackupsLocal);
        }

        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File archivoElegido = fc.getSelectedFile();
        String validacion = controlador.validarBackupCompatible(archivoElegido);
        if (!"OK".equals(validacion)) {
            JOptionPane.showMessageDialog(this,
                    "Archivo rechazado — No es un backup compatible con el sistema:\n\n" + validacion,
                    "Backup Incompatible",
                    JOptionPane.ERROR_MESSAGE);
            return;
        }

        int conf = JOptionPane.showConfirmDialog(this,
                "El backup seleccionado pasó todas las validaciones de integridad y estructura:\n"
                        + archivoElegido.getAbsolutePath() + "\n\n"
                        + "ATENCIÓN: Restaurar este archivo reemplazará los datos actuales del sistema.\n"
                        + "(Se guardará automáticamente un respaldo preventivo previo en la carpeta backups/)\n\n"
                        + "¿Desea continuar con la restauración?",
                "Confirmar Restauración de Backup",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE);
        if (conf != JOptionPane.YES_OPTION) {
            return;
        }

        String resultado = controlador.restaurarBackupDesdeArchivo(archivoElegido);
        if (resultado.startsWith("OK:")) {
            cargarDatosDesdeControlador();
            EstiloUI.refrescarTemaVentanasAbiertas(controlador.getConfiguracionNegocio().getTemaUi());
            if (navegador != null) {
                navegador.actualizarEncabezadoYEstado();
            }
            JOptionPane.showMessageDialog(this, resultado,
                    "Restauración Completada", JOptionPane.INFORMATION_MESSAGE);
        } else {
            JOptionPane.showMessageDialog(this, resultado,
                    "Error al Restaurar Backup", JOptionPane.ERROR_MESSAGE);
        }
    }
}
