package almacen.dao;

import almacen.conexion.ConexionBD;
import almacen.modelo.CajaTurno;
import almacen.modelo.MovimientoCaja;
import almacen.modelo.ResumenArqueoCaja;
import almacen.util.MonedaUtil;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * DAO responsable de gestionar la apertura, movimientos manuales, cálculo de arqueo
 * y cierre transaccional de turnos de caja ({@code CAJA_TURNO} y {@code MOVIMIENTO_CAJA}).
 */
public class CajaTurnoDAO {

    private static final Logger LOGGER = LoggerFactory.getLogger(CajaTurnoDAO.class);

    public CajaTurno obtenerTurnoAbierto() {
        String sql = "SELECT id_turno, id_usuario_apertura, usuario_apertura, fecha_apertura, "
                   + "monto_inicial_efectivo, estado, id_usuario_cierre, usuario_cierre, fecha_cierre, "
                   + "efectivo_esperado, efectivo_contado, diferencia, observacion_cierre "
                   + "FROM CAJA_TURNO WHERE estado = 'ABIERTA' ORDER BY id_turno DESC LIMIT 1";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql);
                 ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return mapearTurno(rs);
                }
            }
        } catch (SQLException e) {
            LOGGER.error("Error al consultar turno de caja abierto", e);
        }
        return null;
    }

    public CajaTurno buscarPorId(int idTurno) {
        String sql = "SELECT id_turno, id_usuario_apertura, usuario_apertura, fecha_apertura, "
                   + "monto_inicial_efectivo, estado, id_usuario_cierre, usuario_cierre, fecha_cierre, "
                   + "efectivo_esperado, efectivo_contado, diferencia, observacion_cierre "
                   + "FROM CAJA_TURNO WHERE id_turno = ?";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, idTurno);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        return mapearTurno(rs);
                    }
                }
            }
        } catch (SQLException e) {
            LOGGER.error("Error al buscar turno de caja #{}", idTurno, e);
        }
        return null;
    }

    public CajaTurno abrirTurno(Integer idUsuario, String nombreUsuario, BigDecimal montoInicial) {
        if (obtenerTurnoAbierto() != null) {
            return null;
        }
        BigDecimal inicial = MonedaUtil.maximoCeroMoneda(montoInicial);
        Timestamp ahora = new Timestamp(System.currentTimeMillis());
        String sql = "INSERT INTO CAJA_TURNO (id_usuario_apertura, usuario_apertura, fecha_apertura, "
                   + "monto_inicial_efectivo, estado) VALUES (?, ?, ?, ?, 'ABIERTA')";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                if (idUsuario != null && idUsuario.intValue() > 0) {
                    ps.setInt(1, idUsuario.intValue());
                } else {
                    ps.setNull(1, Types.INTEGER);
                }
                ps.setString(2, nombreUsuario != null ? nombreUsuario.trim() : "");
                ps.setTimestamp(3, ahora);
                ps.setDouble(4, inicial.doubleValue());
                if (ps.executeUpdate() > 0) {
                    try (ResultSet rs = ps.getGeneratedKeys()) {
                        if (rs.next()) {
                            return buscarPorId(rs.getInt(1));
                        }
                    }
                }
            }
        } catch (SQLException e) {
            LOGGER.error("Error al abrir turno de caja", e);
        }
        return null;
    }

    public boolean registrarMovimientoManual(int idTurno, String tipo, BigDecimal monto,
                                             String concepto, String usuario) {
        BigDecimal montoSeguro = MonedaUtil.maximoCeroMoneda(monto);
        if (idTurno <= 0 || montoSeguro.compareTo(BigDecimal.ZERO) <= 0
                || concepto == null || concepto.trim().isEmpty()) {
            return false;
        }
        String tipoNorm = MovimientoCaja.TIPO_EGRESO.equalsIgnoreCase(tipo)
                ? MovimientoCaja.TIPO_EGRESO
                : MovimientoCaja.TIPO_INGRESO;
        String sql = "INSERT INTO MOVIMIENTO_CAJA (id_turno, fecha_hora, tipo, monto, concepto, usuario) "
                   + "VALUES (?, ?, ?, ?, ?, ?)";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, idTurno);
                ps.setTimestamp(2, new Timestamp(System.currentTimeMillis()));
                ps.setString(3, tipoNorm);
                ps.setDouble(4, montoSeguro.doubleValue());
                ps.setString(5, concepto.trim());
                ps.setString(6, usuario != null ? usuario.trim() : "");
                return ps.executeUpdate() > 0;
            }
        } catch (SQLException e) {
            LOGGER.error("Error al registrar movimiento manual en turno #{}", idTurno, e);
            return false;
        }
    }

    public List<MovimientoCaja> listarMovimientosDelTurno(int idTurno) {
        List<MovimientoCaja> lista = new ArrayList<>();
        String sql = "SELECT id_movimiento, id_turno, fecha_hora, tipo, monto, concepto, usuario "
                   + "FROM MOVIMIENTO_CAJA WHERE id_turno = ? ORDER BY fecha_hora DESC, id_movimiento DESC";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, idTurno);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        lista.add(new MovimientoCaja(
                                rs.getInt("id_movimiento"),
                                rs.getInt("id_turno"),
                                rs.getTimestamp("fecha_hora"),
                                rs.getString("tipo"),
                                MonedaUtil.redondearMoneda(rs.getDouble("monto")),
                                rs.getString("concepto"),
                                rs.getString("usuario")
                        ));
                    }
                }
            }
        } catch (SQLException e) {
            LOGGER.error("Error al listar movimientos del turno #{}", idTurno, e);
        }
        return lista;
    }

    public ResumenArqueoCaja calcularArqueo(int idTurno) {
        CajaTurno turno = buscarPorId(idTurno);
        if (turno == null) {
            return null;
        }
        ResumenArqueoCaja resumen = new ResumenArqueoCaja(turno);
        try {
            Connection conn = ConexionBD.obtenerConexion();

            // 1. Cantidad de ventas válidas y anuladas del turno
            String sqlConteo = "SELECT "
                    + "SUM(CASE WHEN estado_pago <> 'ANULADA' THEN 1 ELSE 0 END) AS validas, "
                    + "SUM(CASE WHEN estado_pago = 'ANULADA' THEN 1 ELSE 0 END) AS anuladas, "
                    + "COALESCE(SUM(CASE WHEN estado_pago <> 'ANULADA' THEN monto_total ELSE 0 END), 0) AS total_valido "
                    + "FROM VENTA WHERE id_turno = ?";
            try (PreparedStatement ps = conn.prepareStatement(sqlConteo)) {
                ps.setInt(1, idTurno);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        resumen.setCantidadVentasValidas(rs.getInt("validas"));
                        resumen.setCantidadVentasAnuladas(rs.getInt("anuladas"));
                        resumen.setTotalVentasValidasDecimal(MonedaUtil.redondearMoneda(rs.getDouble("total_valido")));
                    }
                }
            }

            // 2. Desglose de ventas válidas por medio de pago usando PAGO_VENTA (soporta pagos simples y mixtos)
            String sqlPagos = "SELECT p.metodo_pago, COUNT(*) AS cant, COALESCE(SUM(p.monto), 0) AS total "
                    + "FROM PAGO_VENTA p "
                    + "INNER JOIN VENTA v ON p.id_venta = v.id_venta "
                    + "WHERE v.id_turno = ? AND v.estado_pago <> 'ANULADA' "
                    + "GROUP BY p.metodo_pago";
            boolean hayPagosDesglosados = false;
            int cantDigital = 0;
            BigDecimal montoDigital = MonedaUtil.CERO_MONEDA;
            try (PreparedStatement ps = conn.prepareStatement(sqlPagos)) {
                ps.setInt(1, idTurno);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        hayPagosDesglosados = true;
                        String medio = rs.getString("metodo_pago");
                        int cant = rs.getInt("cant");
                        BigDecimal total = MonedaUtil.redondearMoneda(rs.getDouble("total"));
                        acumularEnMapa(resumen.getVentasPorMedio(), medio, total);
                        if (esMedioTransferenciaOQr(medio)) {
                            cantDigital += cant;
                            montoDigital = montoDigital.add(total);
                        }
                    }
                }
            }

            // Compatibilidad con ventas antiguas del turno que no tuvieran filas en PAGO_VENTA
            if (!hayPagosDesglosados && resumen.getCantidadVentasValidas() > 0) {
                String sqlLegacy = "SELECT metodo_pago, COUNT(*) AS cant, COALESCE(SUM(monto_total), 0) AS total "
                        + "FROM VENTA WHERE id_turno = ? AND estado_pago <> 'ANULADA' GROUP BY metodo_pago";
                try (PreparedStatement ps = conn.prepareStatement(sqlLegacy)) {
                    ps.setInt(1, idTurno);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            String medio = rs.getString("metodo_pago");
                            int cant = rs.getInt("cant");
                            BigDecimal total = MonedaUtil.redondearMoneda(rs.getDouble("total"));
                            acumularEnMapa(resumen.getVentasPorMedio(), medio, total);
                            if (esMedioTransferenciaOQr(medio)) {
                                cantDigital += cant;
                                montoDigital = montoDigital.add(total);
                            }
                        }
                    }
                }
            }

            // 3. Cobros de Cuentas Corrientes (Fiados) registrados en este turno
            String sqlFiados = "SELECT metodo_pago, COUNT(*) AS cant, COALESCE(SUM(monto_entregado), 0) AS total "
                    + "FROM PAGO_DEUDA WHERE id_turno = ? GROUP BY metodo_pago";
            try (PreparedStatement ps = conn.prepareStatement(sqlFiados)) {
                ps.setInt(1, idTurno);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        String medio = rs.getString("metodo_pago");
                        int cant = rs.getInt("cant");
                        BigDecimal total = MonedaUtil.redondearMoneda(rs.getDouble("total"));
                        acumularEnMapa(resumen.getCobrosFiadoPorMedio(), medio, total);
                        if (esMedioTransferenciaOQr(medio)) {
                            cantDigital += cant;
                            montoDigital = montoDigital.add(total);
                        }
                    }
                }
            }

            resumen.setCantidadPagosTransferenciaQr(cantDigital);
            resumen.setMontoPagosTransferenciaQrDecimal(MonedaUtil.redondearMoneda(montoDigital));
            turno.setCantidadPagosTransferenciaQr(cantDigital);
            turno.setMontoPagosTransferenciaQrDecimal(MonedaUtil.redondearMoneda(montoDigital));

            // 4. Movimientos manuales de efectivo (ingresos y egresos)
            String sqlMov = "SELECT tipo, COALESCE(SUM(monto), 0) AS total "
                    + "FROM MOVIMIENTO_CAJA WHERE id_turno = ? GROUP BY tipo";
            BigDecimal ingresos = MonedaUtil.CERO_MONEDA;
            BigDecimal egresos = MonedaUtil.CERO_MONEDA;
            try (PreparedStatement ps = conn.prepareStatement(sqlMov)) {
                ps.setInt(1, idTurno);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        String tipo = rs.getString("tipo");
                        BigDecimal total = MonedaUtil.redondearMoneda(rs.getDouble("total"));
                        if (MovimientoCaja.TIPO_EGRESO.equalsIgnoreCase(tipo)) {
                            egresos = egresos.add(total);
                        } else {
                            ingresos = ingresos.add(total);
                        }
                    }
                }
            }
            resumen.setIngresosManualesDecimal(ingresos);
            resumen.setEgresosManualesDecimal(egresos);

            // Efectivo esperado = Inicial + Ventas EFECTIVO + Cobros Fiado EFECTIVO + Ingresos - Egresos
            BigDecimal efectivoEsperado = turno.getMontoInicialEfectivoDecimal()
                    .add(resumen.getVentasEfectivoDecimal())
                    .add(resumen.getCobrosFiadoEfectivoDecimal())
                    .add(ingresos)
                    .subtract(egresos);
            resumen.setEfectivoEsperadoDecimal(efectivoEsperado);
        } catch (SQLException e) {
            LOGGER.error("Error al calcular arqueo de caja para turno #{}", idTurno, e);
        }
        return resumen;
    }

    public CajaTurno cerrarTurno(int idTurno, Integer idUsuarioCierre, String usuarioCierre,
                                 BigDecimal efectivoContado, String observacion) {
        ResumenArqueoCaja arqueo = calcularArqueo(idTurno);
        if (arqueo == null || !arqueo.getTurno().estaAbierta()) {
            return null;
        }
        BigDecimal esperado = arqueo.getEfectivoEsperadoDecimal();
        BigDecimal contado = MonedaUtil.maximoCeroMoneda(efectivoContado);
        BigDecimal diferencia = MonedaUtil.redondearMoneda(contado.subtract(esperado));
        Timestamp ahora = new Timestamp(System.currentTimeMillis());

        String sql = "UPDATE CAJA_TURNO SET estado = 'CERRADA', id_usuario_cierre = ?, usuario_cierre = ?, "
                   + "fecha_cierre = ?, efectivo_esperado = ?, efectivo_contado = ?, diferencia = ?, "
                   + "observacion_cierre = ? WHERE id_turno = ? AND estado = 'ABIERTA'";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                if (idUsuarioCierre != null && idUsuarioCierre.intValue() > 0) {
                    ps.setInt(1, idUsuarioCierre.intValue());
                } else {
                    ps.setNull(1, Types.INTEGER);
                }
                ps.setString(2, usuarioCierre != null ? usuarioCierre.trim() : "");
                ps.setTimestamp(3, ahora);
                ps.setDouble(4, esperado.doubleValue());
                ps.setDouble(5, contado.doubleValue());
                ps.setDouble(6, diferencia.doubleValue());
                ps.setString(7, observacion != null ? observacion.trim() : "");
                ps.setInt(8, idTurno);
                if (ps.executeUpdate() > 0) {
                    return buscarPorId(idTurno);
                }
            }
        } catch (SQLException e) {
            LOGGER.error("Error al cerrar turno de caja #{}", idTurno, e);
        }
        return null;
    }

    public List<CajaTurno> listarHistorialTurnos(int limite) {
        List<CajaTurno> lista = new ArrayList<>();
        if (limite <= 0) {
            return lista;
        }
        String sql = "SELECT id_turno, id_usuario_apertura, usuario_apertura, fecha_apertura, "
                   + "monto_inicial_efectivo, estado, id_usuario_cierre, usuario_cierre, fecha_cierre, "
                   + "efectivo_esperado, efectivo_contado, diferencia, observacion_cierre "
                   + "FROM CAJA_TURNO ORDER BY id_turno DESC LIMIT ?";
        try {
            Connection conn = ConexionBD.obtenerConexion();
            Map<Integer, CajaTurno> mapaTurnos = new HashMap<>();
            List<Integer> ids = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, limite);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        CajaTurno t = mapearTurno(rs);
                        lista.add(t);
                        Integer key = Integer.valueOf(t.getIdTurno());
                        mapaTurnos.put(key, t);
                        ids.add(key);
                    }
                }
            }
            cargarResumenTransferenciaQrEnLote(conn, ids, mapaTurnos);
        } catch (SQLException e) {
            LOGGER.error("Error al listar historial de turnos de caja", e);
        }
        return lista;
    }

    private void cargarResumenTransferenciaQrEnLote(Connection conn, List<Integer> idsTurnos,
                                                    Map<Integer, CajaTurno> mapaTurnos) throws SQLException {
        if (idsTurnos == null || idsTurnos.isEmpty()) {
            return;
        }
        StringBuilder placeholders = new StringBuilder();
        for (int i = 0; i < idsTurnos.size(); i++) {
            if (i > 0) {
                placeholders.append(',');
            }
            placeholders.append('?');
        }

        // 1. Pagos de ventas válidas por Transferencia / QR (PAGO_VENTA)
        String sqlVentas = "SELECT v.id_turno, p.metodo_pago, COUNT(*) AS cant, COALESCE(SUM(p.monto), 0) AS total "
                + "FROM PAGO_VENTA p "
                + "INNER JOIN VENTA v ON p.id_venta = v.id_venta "
                + "WHERE v.id_turno IN (" + placeholders + ") AND v.estado_pago <> 'ANULADA' "
                + "GROUP BY v.id_turno, p.metodo_pago";
        try (PreparedStatement ps = conn.prepareStatement(sqlVentas)) {
            for (int i = 0; i < idsTurnos.size(); i++) {
                ps.setInt(i + 1, idsTurnos.get(i).intValue());
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String medio = rs.getString("metodo_pago");
                    if (esMedioTransferenciaOQr(medio)) {
                        CajaTurno t = mapaTurnos.get(Integer.valueOf(rs.getInt("id_turno")));
                        if (t != null) {
                            t.setCantidadPagosTransferenciaQr(t.getCantidadPagosTransferenciaQr() + rs.getInt("cant"));
                            t.setMontoPagosTransferenciaQrDecimal(
                                    t.getMontoPagosTransferenciaQrDecimal()
                                            .add(MonedaUtil.redondearMoneda(rs.getDouble("total"))));
                        }
                    }
                }
            }
        }

        // 2. Cobros de Cuentas Corrientes (Fiados) pagados por Transferencia / QR durante el turno
        String sqlFiados = "SELECT id_turno, metodo_pago, COUNT(*) AS cant, COALESCE(SUM(monto_entregado), 0) AS total "
                + "FROM PAGO_DEUDA WHERE id_turno IN (" + placeholders + ") GROUP BY id_turno, metodo_pago";
        try (PreparedStatement ps = conn.prepareStatement(sqlFiados)) {
            for (int i = 0; i < idsTurnos.size(); i++) {
                ps.setInt(i + 1, idsTurnos.get(i).intValue());
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String medio = rs.getString("metodo_pago");
                    if (esMedioTransferenciaOQr(medio)) {
                        CajaTurno t = mapaTurnos.get(Integer.valueOf(rs.getInt("id_turno")));
                        if (t != null) {
                            t.setCantidadPagosTransferenciaQr(t.getCantidadPagosTransferenciaQr() + rs.getInt("cant"));
                            t.setMontoPagosTransferenciaQrDecimal(
                                    t.getMontoPagosTransferenciaQrDecimal()
                                            .add(MonedaUtil.redondearMoneda(rs.getDouble("total"))));
                        }
                    }
                }
            }
        }
    }

    public static boolean esMedioTransferenciaOQr(String medio) {
        if (medio == null || medio.trim().isEmpty()) {
            return false;
        }
        String norm = medio.trim().toUpperCase();
        return norm.contains("TRANSFERENCIA") || norm.contains("QR") || norm.contains("MERCADO PAGO");
    }

    private void acumularEnMapa(Map<String, BigDecimal> mapa, String medio, BigDecimal monto) {
        String key = (medio != null && !medio.trim().isEmpty()) ? medio.trim().toUpperCase() : "EFECTIVO";
        BigDecimal previo = mapa.getOrDefault(key, MonedaUtil.CERO_MONEDA);
        mapa.put(key, MonedaUtil.redondearMoneda(previo.add(monto)));
    }

    private CajaTurno mapearTurno(ResultSet rs) throws SQLException {
        CajaTurno t = new CajaTurno();
        t.setIdTurno(rs.getInt("id_turno"));
        int idAp = rs.getInt("id_usuario_apertura");
        if (!rs.wasNull() && idAp > 0) {
            t.setIdUsuarioApertura(Integer.valueOf(idAp));
        }
        t.setUsuarioApertura(rs.getString("usuario_apertura"));
        t.setFechaApertura(rs.getTimestamp("fecha_apertura"));
        t.setMontoInicialEfectivoDecimal(MonedaUtil.redondearMoneda(rs.getDouble("monto_inicial_efectivo")));
        t.setEstado(rs.getString("estado"));
        int idCie = rs.getInt("id_usuario_cierre");
        if (!rs.wasNull() && idCie > 0) {
            t.setIdUsuarioCierre(Integer.valueOf(idCie));
        }
        t.setUsuarioCierre(rs.getString("usuario_cierre"));
        t.setFechaCierre(rs.getTimestamp("fecha_cierre"));
        t.setEfectivoEsperadoDecimal(MonedaUtil.redondearMoneda(rs.getDouble("efectivo_esperado")));
        t.setEfectivoContadoDecimal(MonedaUtil.redondearMoneda(rs.getDouble("efectivo_contado")));
        t.setDiferenciaDecimal(MonedaUtil.redondearMoneda(rs.getDouble("diferencia")));
        t.setObservacionCierre(rs.getString("observacion_cierre"));
        return t;
    }
}
