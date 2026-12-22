namespace ReUseWeb.Utiles;

/// <summary>
/// L12-05: texto de un botón mientras su acción está en curso, a partir de su texto normal
/// ("Guardar cambios" → "Guardando…", "Eliminar" → "Eliminando…"). Lo usan BotonEnviar, BotonAccion y
/// ModalConfirmacion cuando no se indica TextoProcesando, para que todos los botones digan lo mismo.
/// </summary>
public static class TextosProcesando
{
    private static readonly Dictionary<string, string> Gerundios = new(StringComparer.OrdinalIgnoreCase)
    {
        ["Guardar"] = "Guardando", ["Publicar"] = "Publicando", ["Enviar"] = "Enviando",
        ["Eliminar"] = "Eliminando", ["Confirmar"] = "Confirmando", ["Aceptar"] = "Aceptando",
        ["Rechazar"] = "Rechazando", ["Retirar"] = "Retirando", ["Cancelar"] = "Cancelando",
        ["Crear"] = "Creando", ["Cambiar"] = "Cambiando", ["Agregar"] = "Agregando",
        ["Archivar"] = "Archivando", ["Habilitar"] = "Habilitando", ["Observar"] = "Observando",
        ["Bloquear"] = "Bloqueando", ["Desbloquear"] = "Desbloqueando", ["Suspender"] = "Suspendiendo",
        ["Reactivar"] = "Reactivando", ["Verificar"] = "Verificando", ["Sancionar"] = "Sancionando",
        ["Desestimar"] = "Desestimando", ["Reprogramar"] = "Reprogramando", ["Proponer"] = "Proponiendo",
        ["Cerrar"] = "Cerrando", ["Buscar"] = "Buscando", ["Aplicar"] = "Aplicando",
        ["Marcar"] = "Marcando", ["Quitar"] = "Quitando", ["Calificar"] = "Enviando",
        ["Volver"] = "Publicando", ["Reportar"] = "Enviando", ["Contraofertar"] = "Enviando",
        ["Solicitar"] = "Enviando", ["Ingresar"] = "Ingresando", ["Entrar"] = "Ingresando"
    };

    /// <summary>"Guardar cambios" → "Guardando…". Si el verbo no se conoce, "Procesando…".</summary>
    public static string Para(string? texto)
    {
        string limpio = (texto ?? "").Trim();
        if (limpio.StartsWith("Sí, ", StringComparison.OrdinalIgnoreCase)) limpio = limpio[4..];
        string primera = limpio.Split(' ', 2, StringSplitOptions.RemoveEmptyEntries).FirstOrDefault() ?? "";
        return Gerundios.TryGetValue(primera, out string? gerundio) ? gerundio + "…" : "Procesando…";
    }
}
