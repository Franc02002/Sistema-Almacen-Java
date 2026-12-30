package almacen.dao;

import almacen.conexion.ConexionBD;
import almacen.modelo.Usuario;
import almacen.util.PasswordUtil;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * DAO de autenticación y gestión de usuarios/roles con contraseñas protegidas
 * mediante PBKDF2WithHmacSHA256 + salt aleatorio.
 */
public class UsuarioDAO {

    private static final Logger LOGGER = LoggerFactory.getLogger(UsuarioDAO.class);

    public Usuario autenticar(String username, char[] password) {
        if (username == null || username.trim().isEmpty() || password == null || password.length == 0) {
            return null;
        }
        String sql = "SELECT id_usuario, username, nombre_completo, rol, password_hash, password_salt, "
                   + "activo, debe_cambiar_clave FROM USUARIO "
                   + "WHERE LOWER(username) = LOWER(?) AND activo = TRUE";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, username.trim());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        String salt = rs.getString("password_salt");
                        String hash = rs.getString("password_hash");
                        if (PasswordUtil.verificarPassword(password, salt, hash)) {
                            return mapearUsuario(rs);
                        }
                    }
                }
            }
        } catch (SQLException e) {
            LOGGER.error("Error al autenticar usuario '{}'", username, e);
        }
        return null;
    }

    public Usuario buscarPorId(int idUsuario) {
        String sql = "SELECT id_usuario, username, nombre_completo, rol, activo, debe_cambiar_clave "
                   + "FROM USUARIO WHERE id_usuario = ?";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, idUsuario);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return mapearUsuario(rs);
                    }
                }
            }
        } catch (SQLException e) {
            LOGGER.error("Error al buscar usuario #{}", idUsuario, e);
        }
        return null;
    }

    public Usuario buscarPorUsername(String username) {
        if (username == null || username.trim().isEmpty()) {
            return null;
        }
        String sql = "SELECT id_usuario, username, nombre_completo, rol, activo, debe_cambiar_clave "
                   + "FROM USUARIO WHERE LOWER(username) = LOWER(?)";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, username.trim());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return mapearUsuario(rs);
                    }
                }
            }
        } catch (SQLException e) {
            LOGGER.error("Error al buscar usuario '{}'", username, e);
        }
        return null;
    }

    public List<Usuario> listarTodos() {
        List<Usuario> lista = new ArrayList<>();
        String sql = "SELECT id_usuario, username, nombre_completo, rol, activo, debe_cambiar_clave "
                   + "FROM USUARIO ORDER BY activo DESC, rol ASC, username ASC";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    lista.add(mapearUsuario(rs));
                }
            }
        } catch (SQLException e) {
            LOGGER.error("Error al listar usuarios", e);
        }
        return lista;
    }

    public int contarAdminsActivos() {
        String sql = "SELECT COUNT(*) FROM USUARIO WHERE rol = 'ADMIN' AND activo = TRUE";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql);
                 ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt(1);
                }
            }
        } catch (SQLException e) {
            LOGGER.error("Error al contar administradores activos", e);
        }
        return 0;
    }

    public int crearUsuario(String username, String nombreCompleto, String rol,
                            char[] password, boolean debeCambiarClave) {
        String salt = PasswordUtil.generarSaltBase64();
        String hash = PasswordUtil.hashearPassword(password, salt);
        String rolNorm = Usuario.normalizarRol(rol);

        String sql = "INSERT INTO USUARIO (username, nombre_completo, rol, password_hash, password_salt, "
                   + "activo, debe_cambiar_clave, creado_en) VALUES (?, ?, ?, ?, ?, TRUE, ?, ?)";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, username.trim().toLowerCase());
                ps.setString(2, nombreCompleto.trim());
                ps.setString(3, rolNorm);
                ps.setString(4, hash);
                ps.setString(5, salt);
                ps.setBoolean(6, debeCambiarClave);
                ps.setTimestamp(7, new Timestamp(System.currentTimeMillis()));
                if (ps.executeUpdate() > 0) {
                    try (ResultSet rs = ps.getGeneratedKeys()) {
                        if (rs.next()) {
                            return rs.getInt(1);
                        }
                    }
                }
            }
        } catch (SQLException e) {
            LOGGER.error("Error al crear usuario '{}'", username, e);
        }
        return -1;
    }

    public boolean actualizarUsuario(int idUsuario, String nombreCompleto, String rol, boolean activo) {
        String rolNorm = Usuario.normalizarRol(rol);
        String sql = "UPDATE USUARIO SET nombre_completo = ?, rol = ?, activo = ? WHERE id_usuario = ?";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, nombreCompleto.trim());
                ps.setString(2, rolNorm);
                ps.setBoolean(3, activo);
                ps.setInt(4, idUsuario);
                return ps.executeUpdate() > 0;
            }
        } catch (SQLException e) {
            LOGGER.error("Error al actualizar usuario #{}", idUsuario, e);
            return false;
        }
    }

    public boolean cambiarPassword(int idUsuario, char[] nuevaPassword, boolean debeCambiarClave) {
        String salt = PasswordUtil.generarSaltBase64();
        String hash = PasswordUtil.hashearPassword(nuevaPassword, salt);
        String sql = "UPDATE USUARIO SET password_hash = ?, password_salt = ?, debe_cambiar_clave = ? "
                   + "WHERE id_usuario = ?";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, hash);
                ps.setString(2, salt);
                ps.setBoolean(3, debeCambiarClave);
                ps.setInt(4, idUsuario);
                return ps.executeUpdate() > 0;
            }
        } catch (SQLException e) {
            LOGGER.error("Error al cambiar contraseña del usuario #{}", idUsuario, e);
            return false;
        }
    }

    private Usuario mapearUsuario(ResultSet rs) throws SQLException {
        return new Usuario(
                rs.getInt("id_usuario"),
                rs.getString("username"),
                rs.getString("nombre_completo"),
                rs.getString("rol"),
                rs.getBoolean("activo"),
                rs.getBoolean("debe_cambiar_clave")
        );
    }
}
