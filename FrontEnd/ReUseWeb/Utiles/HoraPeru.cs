namespace ReUseWeb.Utiles;

/// <summary>
/// P-01: hora de Perú (America/Lima, UTC−5, sin horario de verano). Los servidores de AWS están en UTC, así que
/// para validar o mostrar "ahora" se usa esta clase en lugar de DateTime.Now / DateTime.Today.
/// Las fechas que llegan del backend ya están en hora de Perú (texto ISO sin "Z" ni desplazamiento) y no se convierten.
/// </summary>
public static class HoraPeru
{
    private static readonly TimeZoneInfo Zona = BuscarZona();

    /// <summary>Fecha y hora actuales en Perú.</summary>
    public static DateTime Ahora() => DesdeUtc(DateTime.UtcNow);

    /// <summary>Convierte un instante UTC a la hora de Perú.</summary>
    public static DateTime DesdeUtc(DateTime utc) =>
        DateTime.SpecifyKind(TimeZoneInfo.ConvertTimeFromUtc(DateTime.SpecifyKind(utc, DateTimeKind.Utc), Zona), DateTimeKind.Unspecified);

    /// <summary>Fecha actual en Perú (a las 00:00).</summary>
    public static DateTime Hoy() => Ahora().Date;

    // IANA en Linux y en Windows con ICU; "SA Pacific Standard Time" es el nombre de Windows. Si no existe
    // ninguno, UTC−5 fijo (Perú no cambia de hora).
    private static TimeZoneInfo BuscarZona()
    {
        foreach (string id in new[] { "America/Lima", "SA Pacific Standard Time" })
        {
            try
            {
                return TimeZoneInfo.FindSystemTimeZoneById(id);
            }
            catch (Exception ex) when (ex is TimeZoneNotFoundException or InvalidTimeZoneException)
            {
                // Se prueba el siguiente nombre.
            }
        }
        return TimeZoneInfo.CreateCustomTimeZone("Peru", TimeSpan.FromHours(-5), "Hora de Perú", "Hora de Perú");
    }
}
