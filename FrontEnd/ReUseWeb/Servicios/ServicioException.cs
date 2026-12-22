namespace ReUseWeb.Servicios;

/// <summary>
/// Error al consumir un servicio web. Lleva el mensaje que devolvió el backend Java
/// (la regla de negocio incumplida) para mostrarlo tal cual en la pantalla.
/// </summary>
public class ServicioException : Exception
{
    /// <summary>L12-04: código que envía el backend cuando la cuenta está suspendida.</summary>
    public const string CuentaSuspendida = "CUENTA_SUSPENDIDA";

    public int CodigoHttp { get; }

    /// <summary>Código opcional del backend (no se muestra al usuario).</summary>
    public string? Codigo { get; }

    public ServicioException(string mensaje, int codigoHttp = 0, string? codigo = null) : base(mensaje)
    {
        CodigoHttp = codigoHttp;
        Codigo = codigo;
    }

    public ServicioException(string mensaje, Exception causa) : base(mensaje, causa) { }
}
