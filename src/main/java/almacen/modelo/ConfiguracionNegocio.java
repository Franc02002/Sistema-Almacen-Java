package almacen.modelo;

import almacen.util.ConfiguracionEnv;

/**
 * Configuración comercial, operativa, de impresión, apariencia y Mercado Pago
 * administrable desde la interfaz gráfica y persistida en base de datos.
 */
public class ConfiguracionNegocio {

    public static final String TEMA_CLARO = "CLARO";
    public static final String TEMA_OSCURO = "OSCURO";

    private String nombreNegocio;
    private String direccion;
    private String telefono;
    private String cuit;
    private String leyendaPieTicket;
    private String contactoSoporte;
    private boolean promosActivas;
    private int anchoTicketMm;
    private String temaUi;
    private boolean requerirCajaAbierta;
    private ModoRedondeoPrecio modoRedondeoDefecto;
    private String rutaBackupExterno;
    private String mpAccessToken;
    private String mpUserId;
    private String mpExternalPosId;
    private boolean mpModoSimulacion;

    public ConfiguracionNegocio() {
        this.nombreNegocio = ConfiguracionEnv.getNombreNegocio();
        this.direccion = "";
        this.telefono = "";
        this.cuit = "";
        this.leyendaPieTicket = "¡Gracias por su compra! Documento no válido como factura.";
        this.contactoSoporte = ConfiguracionEnv.getContactoSoporte();
        this.promosActivas = true;
        this.anchoTicketMm = 80;
        this.temaUi = TEMA_CLARO;
        this.requerirCajaAbierta = false;
        this.modoRedondeoDefecto = ModoRedondeoPrecio.MAS_CERCANO;
        this.rutaBackupExterno = "";
        this.mpAccessToken = ConfiguracionEnv.getAccessToken();
        this.mpUserId = ConfiguracionEnv.getUserId();
        this.mpExternalPosId = ConfiguracionEnv.getExternalPosId();
        this.mpModoSimulacion = ConfiguracionEnv.isModoSimulacionActivo();
    }

    public String getNombreNegocio() {
        return nombreNegocio;
    }

    public void setNombreNegocio(String nombreNegocio) {
        this.nombreNegocio = (nombreNegocio != null && !nombreNegocio.trim().isEmpty())
                ? nombreNegocio.trim()
                : "Mi Almacén";
    }

    public String getDireccion() {
        return direccion;
    }

    public void setDireccion(String direccion) {
        this.direccion = direccion != null ? direccion.trim() : "";
    }

    public String getTelefono() {
        return telefono;
    }

    public void setTelefono(String telefono) {
        this.telefono = telefono != null ? telefono.trim() : "";
    }

    public String getCuit() {
        return cuit;
    }

    public void setCuit(String cuit) {
        this.cuit = cuit != null ? cuit.trim() : "";
    }

    public String getLeyendaPieTicket() {
        return leyendaPieTicket;
    }

    public void setLeyendaPieTicket(String leyendaPieTicket) {
        this.leyendaPieTicket = leyendaPieTicket != null ? leyendaPieTicket.trim() : "";
    }

    public String getContactoSoporte() {
        return contactoSoporte;
    }

    public void setContactoSoporte(String contactoSoporte) {
        this.contactoSoporte = contactoSoporte != null ? contactoSoporte.trim() : "";
    }

    public boolean isPromosActivas() {
        return promosActivas;
    }

    public void setPromosActivas(boolean promosActivas) {
        this.promosActivas = promosActivas;
    }

    public int getAnchoTicketMm() {
        return anchoTicketMm == 58 ? 58 : 80;
    }

    public void setAnchoTicketMm(int anchoTicketMm) {
        this.anchoTicketMm = (anchoTicketMm == 58) ? 58 : 80;
    }

    public String getTemaUi() {
        return TEMA_OSCURO.equalsIgnoreCase(temaUi) ? TEMA_OSCURO : TEMA_CLARO;
    }

    public void setTemaUi(String temaUi) {
        this.temaUi = TEMA_OSCURO.equalsIgnoreCase(temaUi) ? TEMA_OSCURO : TEMA_CLARO;
    }

    public boolean isRequerirCajaAbierta() {
        return requerirCajaAbierta;
    }

    public void setRequerirCajaAbierta(boolean requerirCajaAbierta) {
        this.requerirCajaAbierta = requerirCajaAbierta;
    }

    public ModoRedondeoPrecio getModoRedondeoDefecto() {
        return modoRedondeoDefecto != null ? modoRedondeoDefecto : ModoRedondeoPrecio.MAS_CERCANO;
    }

    public void setModoRedondeoDefecto(ModoRedondeoPrecio modoRedondeoDefecto) {
        this.modoRedondeoDefecto = modoRedondeoDefecto != null ? modoRedondeoDefecto : ModoRedondeoPrecio.MAS_CERCANO;
    }

    public String getRutaBackupExterno() {
        return rutaBackupExterno;
    }

    public void setRutaBackupExterno(String rutaBackupExterno) {
        this.rutaBackupExterno = rutaBackupExterno != null ? rutaBackupExterno.trim() : "";
    }

    public String getMpAccessToken() {
        return mpAccessToken;
    }

    public void setMpAccessToken(String mpAccessToken) {
        this.mpAccessToken = mpAccessToken != null ? mpAccessToken.trim() : "";
    }

    public String getMpUserId() {
        return mpUserId;
    }

    public void setMpUserId(String mpUserId) {
        this.mpUserId = mpUserId != null ? mpUserId.trim() : "";
    }

    public String getMpExternalPosId() {
        return mpExternalPosId;
    }

    public void setMpExternalPosId(String mpExternalPosId) {
        this.mpExternalPosId = mpExternalPosId != null ? mpExternalPosId.trim() : "";
    }

    public boolean isMpModoSimulacion() {
        return mpModoSimulacion;
    }

    public void setMpModoSimulacion(boolean mpModoSimulacion) {
        this.mpModoSimulacion = mpModoSimulacion;
    }
}
