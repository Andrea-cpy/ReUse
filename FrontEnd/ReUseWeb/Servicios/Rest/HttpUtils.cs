using System.Net;
using System.Net.Http.Json;
using ReUseWeb.DTOs;

namespace ReUseWeb.Servicios.Rest;

/// <summary>
/// Llamadas HTTP al backend Java (mismo patrón visto en clase).
/// Si el backend responde con error, lee {"error": "..."} y lanza ServicioException con ese mensaje.
/// </summary>
public static class HttpUtils
{
    private static readonly HttpClient http = new() { Timeout = TimeSpan.FromSeconds(30) };

    /// <summary>Cabecera que reuse-rest y reuse-reportes exigen en cada petición (C1).</summary>
    public const string CabeceraClave = "X-ReUse-Clave";

    /// <summary>
    /// C1: el backend solo atiende a quien envía la clave compartida del servicio. Se llama una vez al iniciar
    /// (Program.cs) con RestApi:Clave; la clave va en todas las llamadas, también en las de reportes.
    /// </summary>
    public static void ConfigurarClave(string clave)
    {
        http.DefaultRequestHeaders.Remove(CabeceraClave);
        http.DefaultRequestHeaders.Add(CabeceraClave, clave);
    }

    public static async Task<TResponse> DoGet<TResponse>(string url)
    {
        HttpResponseMessage response = await Enviar(() => http.GetAsync(url));
        await VerificarRespuesta(response);
        return (await LeerJson<TResponse>(response))!;
    }

    /// <summary>Igual que DoGet, pero devuelve null si el recurso no existe (404).</summary>
    public static async Task<TResponse?> DoGetOpcional<TResponse>(string url) where TResponse : class
    {
        HttpResponseMessage response = await Enviar(() => http.GetAsync(url));
        if (response.StatusCode == HttpStatusCode.NotFound)
        {
            return null;
        }
        await VerificarRespuesta(response);
        return await LeerJson<TResponse>(response);
    }

    public static async Task<TResponse> DoPost<TRequest, TResponse>(string url, TRequest payload)
    {
        HttpResponseMessage response = await Enviar(() => http.PostAsJsonAsync(url, payload));
        await VerificarRespuesta(response);
        return (await LeerJson<TResponse>(response))!;
    }

    /// <summary>POST sin cuerpo (por ejemplo, enviar una respuesta rápida).</summary>
    public static async Task<TResponse> DoPost<TResponse>(string url)
    {
        HttpResponseMessage response = await Enviar(() => http.PostAsync(url, JsonContent.Create(new { })));
        await VerificarRespuesta(response);
        return (await LeerJson<TResponse>(response))!;
    }

    public static async Task<TResponse> DoPut<TRequest, TResponse>(string url, TRequest payload)
    {
        HttpResponseMessage response = await Enviar(() => http.PutAsJsonAsync(url, payload));
        await VerificarRespuesta(response);
        return (await LeerJson<TResponse>(response))!;
    }

    /// <summary>PUT con cuerpo cuya respuesta no se necesita (204 o cualquier 2xx).</summary>
    public static async Task DoPut<TRequest>(string url, TRequest payload)
    {
        HttpResponseMessage response = await Enviar(() => http.PutAsJsonAsync(url, payload));
        await VerificarRespuesta(response);
    }

    /// <summary>PUT sin cuerpo: las acciones de estado (aceptar, rechazar, archivar...).</summary>
    public static async Task<TResponse> DoPutAccion<TResponse>(string url)
    {
        HttpResponseMessage response = await Enviar(() => http.PutAsync(url, JsonContent.Create(new { })));
        await VerificarRespuesta(response);
        return (await LeerJson<TResponse>(response))!;
    }

    /// <summary>F-01: GET de un archivo (bytes y tipo; por ejemplo, un PDF); null si no existe (404).</summary>
    public static async Task<(byte[] Contenido, string Tipo)?> DoGetBytes(string url)
    {
        HttpResponseMessage response = await Enviar(() => http.GetAsync(url));
        if (response.StatusCode == HttpStatusCode.NotFound)
        {
            return null;
        }
        await VerificarRespuesta(response);
        try
        {
            byte[] contenido = await response.Content.ReadAsByteArrayAsync();
            string tipo = response.Content.Headers.ContentType?.MediaType ?? "application/octet-stream";
            return (contenido, tipo);
        }
        catch (Exception ex) when (ex is HttpRequestException or TaskCanceledException or IOException)
        {
            throw new ServicioException("Se perdió la conexión con ReUse mientras se recibían los datos. Inténtalo de nuevo.", ex);
        }
    }

    public static async Task DoDelete(string url)
    {
        HttpResponseMessage response = await Enviar(() => http.DeleteAsync(url));
        await VerificarRespuesta(response);
    }

    private static async Task<HttpResponseMessage> Enviar(Func<Task<HttpResponseMessage>> llamada)
    {
        try
        {
            return await llamada();
        }
        catch (HttpRequestException ex)
        {
            throw new ServicioException("ReUse no está disponible en este momento. Inténtalo de nuevo en unos minutos.", ex);
        }
        catch (TaskCanceledException ex)
        {
            throw new ServicioException("El servidor de ReUse tardó demasiado en responder.", ex);
        }
    }

    /// <summary>
    /// C12: lee el JSON de una respuesta exitosa. Si el cuerpo no es JSON (por ejemplo, una página HTML del
    /// servidor) o se corta la lectura, lanza ServicioException con un mensaje en español en lugar de caerse.
    /// </summary>
    private static async Task<TResponse?> LeerJson<TResponse>(HttpResponseMessage response)
    {
        try
        {
            return await response.Content.ReadFromJsonAsync<TResponse>();
        }
        catch (Exception ex) when (ex is System.Text.Json.JsonException or NotSupportedException or InvalidOperationException)
        {
            throw new ServicioException("La respuesta del servidor no es válida. Inténtalo de nuevo.", ex);
        }
        catch (Exception ex) when (ex is HttpRequestException or TaskCanceledException or IOException)
        {
            throw new ServicioException("Se perdió la conexión con ReUse mientras se recibían los datos. Inténtalo de nuevo.", ex);
        }
    }

    private static async Task VerificarRespuesta(HttpResponseMessage response)
    {
        if (response.IsSuccessStatusCode)
        {
            return;
        }
        string mensaje = "Ocurrió un problema al procesar tu solicitud. Inténtalo de nuevo.";
        string? codigo = null;
        try
        {
            ErrorDTO? error = await response.Content.ReadFromJsonAsync<ErrorDTO>();
            if (!string.IsNullOrWhiteSpace(error?.Error))
            {
                mensaje = error.Error;
            }
            codigo = error?.Codigo;
        }
        catch (Exception)
        {
            // El cuerpo no era JSON (por ejemplo, una página de error del servidor): se usa el mensaje genérico.
        }
        throw new ServicioException(mensaje, (int)response.StatusCode, codigo);
    }
}
