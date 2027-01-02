package almacen.vista;

import almacen.controlador.ControladorAlmacen;
import almacen.modelo.Usuario;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;

/**
 * Panel de Administración de Usuarios y Roles (exclusivo para rol ADMIN).
 */
public class VentanaGestionUsuarios extends JPanel {

    private final ControladorAlmacen controlador;
    private final VentanaMenuPrincipal navegador;
    private final List<Usuario> usuariosCargados = new ArrayList<>();

    private JTable tablaUsuarios;
    private DefaultTableModel modeloTabla;
    private JTextField txtUsername;
    private JTextField txtNombreCompleto;
    private JComboBox<String> cmbRol;
    private JPasswordField txtPasswordInicial;
    private JCheckBox chkActivo;
    private int idUsuarioEditando = 0;

    public VentanaGestionUsuarios(ControladorAlmacen controlador, VentanaMenuPrincipal navegador) {
        this.controlador = controlador;
        this.navegador = navegador;
        inicializarUI();
    }

    public void alMostrarPanel() {
        recargarTabla();
    }

    private void inicializarUI() {
        setLayout(new BorderLayout(10, 10));
        setBackground(EstiloUI.COLOR_FONDO_VENTANA);

        JButton btnCambiarClave = new JButton("Cambiar Contraseña del Seleccionado");
        btnCambiarClave.setFont(new Font("SansSerif", Font.BOLD, 13));
        btnCambiarClave.setBackground(EstiloUI.COLOR_BOTON_ADVERTENCIA);
        btnCambiarClave.setForeground(Color.WHITE);
        btnCambiarClave.setFocusPainted(false);
        btnCambiarClave.addActionListener(e -> dialogoCambiarClaveSeleccionado());

        JPanel banner = EstiloUI.crearBarraEncabezadoSeccion(
                "USUARIOS Y PERMISOS (ADMIN / ENCARGADO / CAJERO)",
                e -> {
                    if (navegador != null) {
                        navegador.volverAtras();
                    }
                },
                btnCambiarClave);
        add(banner, BorderLayout.NORTH);

        JPanel panelCentro = new JPanel(new BorderLayout(12, 10));
        panelCentro.setOpaque(false);
        panelCentro.setBorder(BorderFactory.createEmptyBorder(4, 12, 12, 12));

        // Formulario izquierdo
        JPanel panelForm = new JPanel(new GridBagLayout());
        panelForm.setBackground(Color.WHITE);
        panelForm.setPreferredSize(new Dimension(340, 400));
        panelForm.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder(" Alta / Edición de Usuario "),
                BorderFactory.createEmptyBorder(10, 12, 10, 12)));

        txtUsername = new JTextField(16);
        txtUsername.setFont(EstiloUI.FUENTE_CAMPO);
        txtNombreCompleto = new JTextField(16);
        txtNombreCompleto.setFont(EstiloUI.FUENTE_CAMPO);
        cmbRol = new JComboBox<>(new String[] {
            Usuario.ROL_CAJERO, Usuario.ROL_ENCARGADO, Usuario.ROL_ADMIN
        });
        cmbRol.setFont(EstiloUI.FUENTE_CAMPO);
        txtPasswordInicial = new JPasswordField(16);
        txtPasswordInicial.setFont(EstiloUI.FUENTE_CAMPO);
        chkActivo = new JCheckBox("Usuario activo", true);
        chkActivo.setOpaque(false);
        chkActivo.setFont(EstiloUI.FUENTE_ETIQUETA);

        int f = 0;
        agregarCampo(panelForm, f++, "Usuario (login):", txtUsername);
        agregarCampo(panelForm, f++, "Nombre Completo:", txtNombreCompleto);
        agregarCampo(panelForm, f++, "Rol:", cmbRol);
        agregarCampo(panelForm, f++, "Contraseña (alta):", txtPasswordInicial);

        GridBagConstraints gbcChk = new GridBagConstraints();
        gbcChk.gridx = 0;
        gbcChk.gridy = f++;
        gbcChk.gridwidth = 2;
        gbcChk.anchor = GridBagConstraints.WEST;
        gbcChk.insets = new Insets(6, 4, 10, 4);
        panelForm.add(chkActivo, gbcChk);

        JPanel panelBtns = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 4));
        panelBtns.setOpaque(false);

        JButton btnGuardar = new JButton("Guardar Usuario");
        btnGuardar.setFont(EstiloUI.FUENTE_ETIQUETA);
        btnGuardar.setBackground(EstiloUI.COLOR_BOTON_EXITO);
        btnGuardar.setForeground(Color.WHITE);
        btnGuardar.addActionListener(e -> guardarUsuario());

        JButton btnLimpiar = new JButton("Nuevo / Limpiar");
        btnLimpiar.setFont(EstiloUI.FUENTE_ETIQUETA);
        btnLimpiar.addActionListener(e -> limpiarFormulario());

        panelBtns.add(btnGuardar);
        panelBtns.add(btnLimpiar);

        GridBagConstraints gbcBtns = new GridBagConstraints();
        gbcBtns.gridx = 0;
        gbcBtns.gridy = f++;
        gbcBtns.gridwidth = 2;
        gbcBtns.fill = GridBagConstraints.HORIZONTAL;
        panelForm.add(panelBtns, gbcBtns);

        GridBagConstraints gbcPush = new GridBagConstraints();
        gbcPush.gridx = 0;
        gbcPush.gridy = f;
        gbcPush.weighty = 1.0;
        panelForm.add(new JPanel() {
            {
                setOpaque(false);
            }
        }, gbcPush);

        panelCentro.add(panelForm, BorderLayout.WEST);

        // Tabla derecha
        String[] cols = new String[] { "ID", "Usuario", "Nombre Completo", "Rol", "Estado" };
        modeloTabla = new DefaultTableModel(cols, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        tablaUsuarios = EstiloUI.crearTabla(modeloTabla);
        EstiloUI.configurarTabla(tablaUsuarios);
        tablaUsuarios.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        tablaUsuarios.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                cargarSeleccion();
            }
        });

        JScrollPane scroll = new JScrollPane(tablaUsuarios);
        scroll.setBorder(BorderFactory.createTitledBorder(" Usuarios Registrados "));
        panelCentro.add(scroll, BorderLayout.CENTER);

        add(panelCentro, BorderLayout.CENTER);
    }

    private void agregarCampo(JPanel p, int fila, String label, java.awt.Component comp) {
        GridBagConstraints g1 = new GridBagConstraints();
        g1.gridx = 0;
        g1.gridy = fila;
        g1.anchor = GridBagConstraints.WEST;
        g1.insets = new Insets(5, 4, 5, 8);
        JLabel l = new JLabel(label);
        l.setFont(EstiloUI.FUENTE_ETIQUETA);
        p.add(l, g1);

        GridBagConstraints g2 = new GridBagConstraints();
        g2.gridx = 1;
        g2.gridy = fila;
        g2.weightx = 1.0;
        g2.fill = GridBagConstraints.HORIZONTAL;
        g2.insets = new Insets(5, 4, 5, 4);
        p.add(comp, g2);
    }

    private void recargarTabla() {
        usuariosCargados.clear();
        usuariosCargados.addAll(controlador.listarUsuarios());
        modeloTabla.setRowCount(0);
        for (Usuario u : usuariosCargados) {
            modeloTabla.addRow(new Object[] {
                Integer.valueOf(u.getIdUsuario()),
                u.getUsername(),
                u.getNombreCompleto(),
                u.getRol(),
                u.isActivo() ? "ACTIVO" : "INACTIVO"
            });
        }
        limpiarFormulario();
    }

    private void cargarSeleccion() {
        int row = tablaUsuarios.getSelectedRow();
        if (row < 0 || row >= usuariosCargados.size()) {
            return;
        }
        Usuario u = usuariosCargados.get(row);
        idUsuarioEditando = u.getIdUsuario();
        txtUsername.setText(u.getUsername());
        txtUsername.setEditable(false);
        txtNombreCompleto.setText(u.getNombreCompleto());
        cmbRol.setSelectedItem(u.getRol());
        txtPasswordInicial.setText("");
        txtPasswordInicial.setEnabled(false);
        chkActivo.setSelected(u.isActivo());
    }

    private void limpiarFormulario() {
        idUsuarioEditando = 0;
        txtUsername.setText("");
        txtUsername.setEditable(true);
        txtNombreCompleto.setText("");
        cmbRol.setSelectedItem(Usuario.ROL_CAJERO);
        txtPasswordInicial.setText("");
        txtPasswordInicial.setEnabled(true);
        chkActivo.setSelected(true);
        tablaUsuarios.clearSelection();
    }

    private void guardarUsuario() {
        String rta;
        if (idUsuarioEditando <= 0) {
            char[] pass = txtPasswordInicial.getPassword();
            try {
                rta = controlador.crearUsuario(
                        txtUsername.getText().trim(),
                        txtNombreCompleto.getText().trim(),
                        (String) cmbRol.getSelectedItem(),
                        pass);
            } finally {
                Arrays.fill(pass, '\0');
            }
        } else {
            rta = controlador.actualizarUsuario(
                    idUsuarioEditando,
                    txtNombreCompleto.getText().trim(),
                    (String) cmbRol.getSelectedItem(),
                    chkActivo.isSelected());
        }
        JOptionPane.showMessageDialog(this, rta);
        if (rta.startsWith("OK:")) {
            recargarTabla();
            if (navegador != null) {
                navegador.actualizarEncabezadoYEstado();
            }
        }
    }

    private void dialogoCambiarClaveSeleccionado() {
        if (idUsuarioEditando <= 0) {
            JOptionPane.showMessageDialog(this, "Seleccione primero un usuario de la tabla.");
            return;
        }
        JPasswordField pf1 = new JPasswordField(18);
        JPasswordField pf2 = new JPasswordField(18);
        JPanel panel = new JPanel(new GridLayout(0, 1, 4, 4));
        panel.add(new JLabel("Nueva contraseña para '" + txtUsername.getText() + "':"));
        panel.add(pf1);
        panel.add(new JLabel("Repetir contraseña:"));
        panel.add(pf2);

        int opt = JOptionPane.showConfirmDialog(this, panel, "Cambiar Contraseña", JOptionPane.OK_CANCEL_OPTION);
        if (opt == JOptionPane.OK_OPTION) {
            char[] c1 = pf1.getPassword();
            char[] c2 = pf2.getPassword();
            try {
                if (!Arrays.equals(c1, c2)) {
                    JOptionPane.showMessageDialog(this, "Las contraseñas no coinciden.", "Error", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                String rta = controlador.cambiarPasswordUsuario(idUsuarioEditando, c1);
                JOptionPane.showMessageDialog(this, rta);
            } finally {
                Arrays.fill(c1, '\0');
                Arrays.fill(c2, '\0');
            }
        }
    }
}
