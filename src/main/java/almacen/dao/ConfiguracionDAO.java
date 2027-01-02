package almacen.dao;

import almacen.conexion.ConexionBD;
import almacen.modelo.ConfiguracionNegocio;
import almacen.modelo.ModoRedondeoPrecio;
import almacen.modelo.PromocionCategoria;
import almacen.util.ConfiguracionEnv;
import almacen.util.GestorPromociones;
import almacen.util.MonedaUtil;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * DAO encargado de persistir la configuración general del comercio
 * ({@code CONFIGURACION_NEGOCIO}) y las reglas de promociones por categoría
 * ({@code PROMOCION_CATEGORIA}), manteniendo sincronizados en memoria
 * {@link GestorPromociones}, {@link ConfiguracionEnv} y la ruta de backup externo.
 */
public class ConfiguracionDAO {

    private static final Logger LOGGER = LoggerFactory.getLogger(ConfiguracionDAO.class);

    public ConfiguracionNegocio cargarConfiguracion() {
        ConfiguracionNegocio cfg = new ConfiguracionNegocio();
        Map<String, String> valores = new HashMap<>();

        String sql = "SELECT clave, valor FROM CONFIGURACION_NEGOCIO";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    valores.put(rs.getString("clave"), rs.getString("valor"));
                }
            }
        } catch (SQLException e) {
            LOGGER.error("Error al leer CONFIGURACION_NEGOCIO", e);
        }

        if (valores.containsKey("negocio_nombre") && !valores.get("negocio_nombre").isEmpty()) {
            cfg.setNombreNegocio(valores.get("negocio_nombre"));
        }
        if (valores.containsKey("negocio_direccion")) {
            cfg.setDireccion(valores.get("negocio_direccion"));
        }
        if (valores.containsKey("negocio_telefono")) {
            cfg.setTelefono(valores.get("negocio_telefono"));
        }
        if (valores.containsKey("negocio_cuit")) {
            cfg.setCuit(valores.get("negocio_cuit"));
        }
        if (valores.containsKey("ticket_pie")) {
            cfg.setLeyendaPieTicket(valores.get("ticket_pie"));
        }
        if (valores.containsKey("soporte_contacto") && !valores.get("soporte_contacto").isEmpty()) {
            cfg.setContactoSoporte(valores.get("soporte_contacto"));
        }
        if (valores.containsKey("promos_activas")) {
            cfg.setPromosActivas("true".equalsIgnoreCase(valores.get("promos_activas")));
        }
        if (valores.containsKey("ancho_ticket_mm")) {
            try {
                cfg.setAnchoTicketMm(Integer.parseInt(valores.get("ancho_ticket_mm")));
            } catch (NumberFormatException exIgnorado) {
                cfg.setAnchoTicketMm(80);
            }
        }
        if (valores.containsKey("tema_ui")) {
            cfg.setTemaUi(valores.get("tema_ui"));
        }
        if (valores.containsKey("requerir_caja_abierta")) {
            cfg.setRequerirCajaAbierta("true".equalsIgnoreCase(valores.get("requerir_caja_abierta")));
        }
        if (valores.containsKey("modo_redondeo_precio")) {
            cfg.setModoRedondeoDefecto(ModoRedondeoPrecio.desdeTexto(valores.get("modo_redondeo_precio")));
        }
        if (valores.containsKey("ruta_backup_externo")) {
            cfg.setRutaBackupExterno(valores.get("ruta_backup_externo"));
        }
        if (valores.containsKey("mp_access_token") && !valores.get("mp_access_token").isEmpty()) {
            cfg.setMpAccessToken(valores.get("mp_access_token"));
        }
        if (valores.containsKey("mp_user_id") && !valores.get("mp_user_id").isEmpty()) {
            cfg.setMpUserId(valores.get("mp_user_id"));
        }
        if (valores.containsKey("mp_external_pos_id") && !valores.get("mp_external_pos_id").isEmpty()) {
            cfg.setMpExternalPosId(valores.get("mp_external_pos_id"));
        }
        if (valores.containsKey("mp_modo_simulacion")) {
            cfg.setMpModoSimulacion("true".equalsIgnoreCase(valores.get("mp_modo_simulacion")));
        }

        sincronizarEnMemoria(cfg, listarPromociones());
        return cfg;
    }

    public boolean guardarConfiguracion(ConfiguracionNegocio cfg) {
        if (cfg == null) {
            return false;
        }
        Map<String, String> pares = new HashMap<>();
        pares.put("negocio_nombre", cfg.getNombreNegocio());
        pares.put("negocio_direccion", cfg.getDireccion());
        pares.put("negocio_telefono", cfg.getTelefono());
        pares.put("negocio_cuit", cfg.getCuit());
        pares.put("ticket_pie", cfg.getLeyendaPieTicket());
        pares.put("soporte_contacto", cfg.getContactoSoporte());
        pares.put("promos_activas", String.valueOf(cfg.isPromosActivas()));
        pares.put("ancho_ticket_mm", String.valueOf(cfg.getAnchoTicketMm()));
        pares.put("tema_ui", cfg.getTemaUi());
        pares.put("requerir_caja_abierta", String.valueOf(cfg.isRequerirCajaAbierta()));
        pares.put("modo_redondeo_precio", cfg.getModoRedondeoDefecto().name());
        pares.put("ruta_backup_externo", cfg.getRutaBackupExterno());
        pares.put("mp_access_token", cfg.getMpAccessToken());
        pares.put("mp_user_id", cfg.getMpUserId());
        pares.put("mp_external_pos_id", cfg.getMpExternalPosId());
        pares.put("mp_modo_simulacion", String.valueOf(cfg.isMpModoSimulacion()));

        Connection conn = null;
        try {
            conn = ConexionBD.obtenerConexion();
            conn.setAutoCommit(false);

            String sqlUpd = "UPDATE CONFIGURACION_NEGOCIO SET valor = ? WHERE clave = ?";
            String sqlIns = "INSERT INTO CONFIGURACION_NEGOCIO (clave, valor) VALUES (?, ?)";

            try (PreparedStatement psUpd = conn.prepareStatement(sqlUpd);
                 PreparedStatement psIns = conn.prepareStatement(sqlIns)) {
                for (Map.Entry<String, String> entry : pares.entrySet()) {
                    String val = entry.getValue() != null ? entry.getValue() : "";
                    psUpd.setString(1, val);
                    psUpd.setString(2, entry.getKey());
                    int filas = psUpd.executeUpdate();
                    if (filas == 0) {
                        psIns.setString(1, entry.getKey());
                        psIns.setString(2, val);
                        psIns.executeUpdate();
                    }
                }
            }

            conn.commit();
            conn.setAutoCommit(true);
            sincronizarEnMemoria(cfg, listarPromociones());
            return true;
        } catch (SQLException e) {
            LOGGER.error("Error al guardar CONFIGURACION_NEGOCIO", e);
            if (conn != null) {
                try {
                    conn.rollback();
                    conn.setAutoCommit(true);
                } catch (SQLException exRoll) {
                    LOGGER.error("Error en rollback de configuración", exRoll);
                }
            }
            return false;
        }
    }

    public List<PromocionCategoria> listarPromociones() {
        List<PromocionCategoria> lista = new ArrayList<>();
        String sql = "SELECT id_promocion, categoria, cantidad_minima, porcentaje_descuento, activa "
                   + "FROM PROMOCION_CATEGORIA ORDER BY categoria ASC, cantidad_minima ASC";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    lista.add(new PromocionCategoria(
                            rs.getInt("id_promocion"),
                            rs.getString("categoria"),
                            rs.getInt("cantidad_minima"),
                            MonedaUtil.redondearMoneda(rs.getDouble("porcentaje_descuento")),
                            rs.getBoolean("activa")
                    ));
                }
            }
        } catch (SQLException e) {
            LOGGER.error("Error al listar promociones por categoría", e);
        }
        return lista;
    }

    public int insertarPromocion(PromocionCategoria promo) {
        String sql = "INSERT INTO PROMOCION_CATEGORIA (categoria, cantidad_minima, porcentaje_descuento, activa) "
                   + "VALUES (?, ?, ?, ?)";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, promo.getCategoria());
                ps.setInt(2, promo.getCantidadMinima());
                ps.setDouble(3, promo.getPorcentajeDescuentoDecimal().doubleValue());
                ps.setBoolean(4, promo.isActiva());
                if (ps.executeUpdate() > 0) {
                    try (ResultSet rs = ps.getGeneratedKeys()) {
                        if (rs.next()) {
                            int id = rs.getInt(1);
                            promo.setIdPromocion(id);
                            refrescarPromocionesEnMemoria();
                            return id;
                        }
                    }
                }
            }
        } catch (SQLException e) {
            LOGGER.error("Error al insertar promoción para '{}'", promo.getCategoria(), e);
        }
        return -1;
    }

    public boolean actualizarPromocion(PromocionCategoria promo) {
        String sql = "UPDATE PROMOCION_CATEGORIA SET categoria = ?, cantidad_minima = ?, "
                   + "porcentaje_descuento = ?, activa = ? WHERE id_promocion = ?";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, promo.getCategoria());
                ps.setInt(2, promo.getCantidadMinima());
                ps.setDouble(3, promo.getPorcentajeDescuentoDecimal().doubleValue());
                ps.setBoolean(4, promo.isActiva());
                ps.setInt(5, promo.getIdPromocion());
                boolean ok = ps.executeUpdate() > 0;
                if (ok) {
                    refrescarPromocionesEnMemoria();
                }
                return ok;
            }
        } catch (SQLException e) {
            LOGGER.error("Error al actualizar promoción #{}", promo.getIdPromocion(), e);
            return false;
        }
    }

    public boolean eliminarPromocion(int idPromocion) {
        String sql = "DELETE FROM PROMOCION_CATEGORIA WHERE id_promocion = ?";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, idPromocion);
                boolean ok = ps.executeUpdate() > 0;
                if (ok) {
                    refrescarPromocionesEnMemoria();
                }
                return ok;
            }
        } catch (SQLException e) {
            LOGGER.error("Error al eliminar promoción #{}", idPromocion, e);
            return false;
        }
    }

    public void refrescarPromocionesEnMemoria() {
        boolean activas = true;
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT valor FROM CONFIGURACION_NEGOCIO WHERE clave = 'promos_activas'");
                 ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    activas = "true".equalsIgnoreCase(rs.getString("valor"));
                }
            }
        } catch (SQLException exIgnorado) {
            // Mantener valor por defecto
        }
        GestorPromociones.actualizarConfiguracion(activas, listarPromociones());
    }

    private void sincronizarEnMemoria(ConfiguracionNegocio cfg, List<PromocionCategoria> promos) {
        GestorPromociones.actualizarConfiguracion(cfg.isPromosActivas(), promos);
        ConexionBD.configurarRutaBackupExterno(cfg.getRutaBackupExterno());

        Map<String, String> overrides = new HashMap<>();
        overrides.put("NEGOCIO_NOMBRE", cfg.getNombreNegocio());
        overrides.put("SOPORTE_CONTACTO", cfg.getContactoSoporte());
        overrides.put("MP_MODO_SIMULACION", String.valueOf(cfg.isMpModoSimulacion()));
        if (!cfg.getMpAccessToken().isEmpty()) {
            overrides.put("ACCESS_TOKEN", cfg.getMpAccessToken());
        }
        if (!cfg.getMpUserId().isEmpty()) {
            overrides.put("USER_ID", cfg.getMpUserId());
        }
        if (!cfg.getMpExternalPosId().isEmpty()) {
            overrides.put("EXTERNAL_POS_ID", cfg.getMpExternalPosId());
        }
        ConfiguracionEnv.aplicarOverridesUi(overrides);
    }
}
