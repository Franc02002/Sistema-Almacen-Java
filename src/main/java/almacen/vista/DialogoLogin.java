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
import java.awt.Window;
import java.util.Arrays;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingConstants;

/**
 * Diálogo modal de inicio de sesión con soporte para cambio inicial de clave
 * del administrador por defecto.
 */
public class DialogoLogin extends JDialog {

    private final ControladorAlmacen controlador;
    private JTextField txtUsuario;
    private JPasswordField txtPassword;
    private JLabel lblMensajeError;
    private boolean autenticado = false;

    public DialogoLogin(Window padre, ControladorAlmacen controlador) {
        super(padre, "Iniciar Sesión — Sistema POS de Almacén", ModalityType.APPLICATION_MODAL);
        this.controlador = controlador;
        inicializarUI();
        EstiloUI.ajustarDialogoAPantalla(this, padre, 460, 340, 420, 310);
    }

    private void inicializarUI() {
        setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        setLayout(new BorderLayout(10, 10));
        getContentPane().setBackground(EstiloUI.COLOR_FONDO_VENTANA);

        JPanel panelEncabezado = new JPanel(new GridLayout(2, 1, 2, 2));
        panelEncabezado.setBackground(EstiloUI.COLOR_ENCABEZADO);
        panelEncabezado.setBorder(BorderFactory.createEmptyBorder(14, 18, 14, 18));

        JLabel lblTitulo = new JLabel(controlador.getConfiguracionNegocio().getNombreNegocio().toUpperCase(),
                SwingConstants.CENTER);
        lblTitulo.setFont(new Font("SansSerif", Font.BOLD, 19));
        lblTitulo.setForeground(Color.WHITE);

        JLabel lblSub = new JLabel("Ingreso de Operador / Administrador", SwingConstants.CENTER);
        lblSub.setFont(new Font("SansSerif", Font.PLAIN, 13));
        lblSub.setForeground(new Color(207, 226, 243));

        panelEncabezado.add(lblTitulo);
        panelEncabezado.add(lblSub);
        add(panelEncabezado, BorderLayout.NORTH);

        JPanel panelForm = new JPanel(new GridBagLayout());
        panelForm.setBackground(Color.WHITE);
        panelForm.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createEmptyBorder(8, 18, 4, 18),
                BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(new Color(205, 214, 224), 1),
                        BorderFactory.createEmptyBorder(16, 18, 14, 18))));

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 6, 6, 6);
        gbc.anchor = GridBagConstraints.WEST;

        JLabel lblUsr = new JLabel("Usuario:");
        lblUsr.setFont(EstiloUI.FUENTE_ETIQUETA);
        txtUsuario = new JTextField(18);
        txtUsuario.setFont(EstiloUI.FUENTE_CAMPO);
        txtUsuario.setPreferredSize(new Dimension(220, 34));

        JLabel lblPass = new JLabel("Contraseña:");
        lblPass.setFont(EstiloUI.FUENTE_ETIQUETA);
        txtPassword = new JPasswordField(18);
        txtPassword.setFont(EstiloUI.FUENTE_CAMPO);
        txtPassword.setPreferredSize(new Dimension(220, 34));

        lblMensajeError = new JLabel(" ");
        lblMensajeError.setFont(new Font("SansSerif", Font.BOLD, 12));
        lblMensajeError.setForeground(EstiloUI.COLOR_BOTON_PELIGRO);

        gbc.gridx = 0;
        gbc.gridy = 0;
        panelForm.add(lblUsr, gbc);
        gbc.gridx = 1;
        gbc.weightx = 1.0;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        panelForm.add(txtUsuario, gbc);

        gbc.gridx = 0;
        gbc.gridy = 1;
        gbc.weightx = 0.0;
        gbc.fill = GridBagConstraints.NONE;
        panelForm.add(lblPass, gbc);
        gbc.gridx = 1;
        gbc.weightx = 1.0;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        panelForm.add(txtPassword, gbc);

        gbc.gridx = 0;
        gbc.gridy = 2;
        gbc.gridwidth = 2;
        panelForm.add(lblMensajeError, gbc);

        // Si el usuario admin inicial aún tiene debe_cambiar_clave = true, mostrar ayuda discreta
        boolean mostrarAyudaInicial = false;
        for (Usuario u : controlador.listarUsuarios()) {
            if ("admin".equalsIgnoreCase(u.getUsername()) && u.isDebeCambiarClave()) {
                mostrarAyudaInicial = true;
                break;
            }
        }
        if (mostrarAyudaInicial) {
            JLabel lblTip = new JLabel("Primer ingreso: usuario 'admin' / clave 'admin123'", SwingConstants.CENTER);
            lblTip.setFont(new Font("SansSerif", Font.ITALIC, 12));
            lblTip.setForeground(new Color(90, 100, 115));
            gbc.gridy = 3;
            panelForm.add(lblTip, gbc);
            txtUsuario.setText("admin");
        }

        add(panelForm, BorderLayout.CENTER);

        JPanel panelBotones = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 8));
        panelBotones.setBackground(EstiloUI.COLOR_FONDO_VENTANA);
        panelBotones.setBorder(BorderFactory.createEmptyBorder(0, 14, 8, 14));

        JButton btnSalir = new JButton("Cancelar");
        btnSalir.setFont(EstiloUI.FUENTE_ETIQUETA);
        btnSalir.addActionListener(e -> {
            autenticado = false;
            dispose();
        });

        JButton btnIngresar = new JButton("INGRESAR");
        btnIngresar.setFont(new Font("SansSerif", Font.BOLD, 14));
        btnIngresar.setBackground(EstiloUI.COLOR_BOTON_EXITO);
        btnIngresar.setForeground(Color.WHITE);
        btnIngresar.setFocusPainted(false);
        btnIngresar.setPreferredSize(new Dimension(130, 36));
        btnIngresar.addActionListener(e -> intentarIngresar());

        panelBotones.add(btnSalir);
        panelBotones.add(btnIngresar);
        add(panelBotones, BorderLayout.SOUTH);

        getRootPane().setDefaultButton(btnIngresar);
    }

    private void intentarIngresar() {
        String usr = txtUsuario.getText().trim();
        char[] pass = txtPassword.getPassword();
        try {
            Usuario u = controlador.iniciarSesion(usr, pass);
            if (u == null) {
                lblMensajeError.setText("Usuario o contraseña incorrectos (o usuario inactivo).");
                txtPassword.setText("");
                txtPassword.requestFocusInWindow();
                return;
            }
            autenticado = true;
            if (u.isDebeCambiarClave()) {
                ofrecerCambioClaveInicial(u);
            }
            dispose();
        } finally {
            Arrays.fill(pass, '\0');
        }
    }

    private void ofrecerCambioClaveInicial(Usuario u) {
        JPasswordField pfNueva = new JPasswordField(18);
        JPasswordField pfConfirm = new JPasswordField(18);
        JPanel p = new JPanel(new GridLayout(0, 1, 4, 4));
        p.add(new JLabel("Por seguridad, cambie la contraseña por defecto de '" + u.getUsername() + "':"));
        p.add(new JLabel("Nueva contraseña (mín. 4 caracteres):"));
        p.add(pfNueva);
        p.add(new JLabel("Confirmar contraseña:"));
        p.add(pfConfirm);

        int opt = JOptionPane.showConfirmDialog(
                this, p, "Cambiar Contraseña Inicial",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.INFORMATION_MESSAGE);
        if (opt == JOptionPane.OK_OPTION) {
            char[] c1 = pfNueva.getPassword();
            char[] c2 = pfConfirm.getPassword();
            try {
                if (!Arrays.equals(c1, c2)) {
                    JOptionPane.showMessageDialog(this, "Las contraseñas no coinciden. Puede cambiarla luego desde Usuarios.");
                } else {
                    String rta = controlador.cambiarPasswordUsuario(u.getIdUsuario(), c1);
                    JOptionPane.showMessageDialog(this, rta);
                }
            } finally {
                Arrays.fill(c1, '\0');
                Arrays.fill(c2, '\0');
            }
        }
    }

    public boolean isAutenticado() {
        return autenticado;
    }
}
