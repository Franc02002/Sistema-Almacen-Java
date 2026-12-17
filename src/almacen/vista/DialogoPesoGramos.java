package almacen.vista;

import almacen.controlador.ControladorAlmacen;
import almacen.modelo.Producto;
import java.awt.Window;

/**
 * Clase de compatibilidad que hereda el comportamiento unificado de {@link DialogoPesoKilo}:
 * solicita únicamente el monto total en pesos ($) que abonará el cliente y delega en la capa
 * Lógica el cálculo matemático de los kilos/gramos vendidos (Monto / Precio por Kilo).
 */
public class DialogoPesoGramos extends DialogoPesoKilo {

    public DialogoPesoGramos(Window ventanaPadre, Producto producto, ControladorAlmacen controlador) {
        super(ventanaPadre, producto, controlador);
    }
}
