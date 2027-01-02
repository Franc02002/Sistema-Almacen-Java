package almacen.modelo;

/**
 * Representa un usuario del sistema con control de acceso basado en roles
 * ({@link #ROL_ADMIN} o {@link #ROL_CAJERO}).
 */
public class Usuario {

    public static final String ROL_ADMIN = "ADMIN";
    public static final String ROL_ENCARGADO = "ENCARGADO";
    public static final String ROL_CAJERO = "CAJERO";

    private int idUsuario;
    private String username;
    private String nombreCompleto;
    private String rol;
    private boolean activo;
    private boolean debeCambiarClave;

    public Usuario() {
        this(0, "", "", ROL_CAJERO, true, false);
    }

    public Usuario(int idUsuario, String username, String nombreCompleto,
                   String rol, boolean activo, boolean debeCambiarClave) {
        this.idUsuario = idUsuario;
        this.username = username != null ? username.trim() : "";
        this.nombreCompleto = nombreCompleto != null ? nombreCompleto.trim() : "";
        this.rol = normalizarRol(rol);
        this.activo = activo;
        this.debeCambiarClave = debeCambiarClave;
    }

    public static String normalizarRol(String rol) {
        if (ROL_ADMIN.equalsIgnoreCase(rol)) {
            return ROL_ADMIN;
        }
        if (ROL_ENCARGADO.equalsIgnoreCase(rol)) {
            return ROL_ENCARGADO;
        }
        return ROL_CAJERO;
    }

    public boolean esAdmin() {
        return ROL_ADMIN.equalsIgnoreCase(this.rol);
    }

    public boolean esEncargado() {
        return ROL_ENCARGADO.equalsIgnoreCase(this.rol);
    }

    public boolean puedeGestionarProductos() {
        return esAdmin() || esEncargado();
    }

    public int getIdUsuario() {
        return idUsuario;
    }

    public void setIdUsuario(int idUsuario) {
        this.idUsuario = idUsuario;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username != null ? username.trim() : "";
    }

    public String getNombreCompleto() {
        return nombreCompleto;
    }

    public void setNombreCompleto(String nombreCompleto) {
        this.nombreCompleto = nombreCompleto != null ? nombreCompleto.trim() : "";
    }

    public String getRol() {
        return rol;
    }

    public void setRol(String rol) {
        this.rol = normalizarRol(rol);
    }

    public boolean isActivo() {
        return activo;
    }

    public void setActivo(boolean activo) {
        this.activo = activo;
    }

    public boolean isDebeCambiarClave() {
        return debeCambiarClave;
    }

    public void setDebeCambiarClave(boolean debeCambiarClave) {
        this.debeCambiarClave = debeCambiarClave;
    }

    @Override
    public String toString() {
        return nombreCompleto + " (" + username + " - " + rol + ")";
    }
}
