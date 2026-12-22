// Chat (RF-08): baja la zona de mensajes hasta el último mensaje.
// Lo importa Chat.razor como módulo (JS interop) después de cada render en que cambian los mensajes.
export function bajarAlFinal(contenedor) {
    if (contenedor) {
        contenedor.scrollTop = contenedor.scrollHeight;
    }
}
