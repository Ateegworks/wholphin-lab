using System;
using System.Threading.Tasks;
using MediaBrowser.Common.Net;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Http;
using Microsoft.AspNetCore.Mvc;
using Microsoft.Extensions.Logging;

namespace Sahra.Power;

/// <summary>One action, for signed-in users on the home network only.</summary>
[ApiController]
[Authorize]
[Route("Sahra")]
public sealed class SleepController : ControllerBase
{
    private readonly INetworkManager _network;
    private readonly ILogger<SleepController> _logger;

    public SleepController(INetworkManager network, ILogger<SleepController> logger)
    {
        _network = network;
        _logger = logger;
    }

    [HttpPost("Sleep")]
    public IActionResult Sleep()
    {
        var remote = HttpContext.Connection.RemoteIpAddress;
        if (remote is null || !_network.IsInLocalNetwork(remote))
        {
            return StatusCode(StatusCodes.Status403Forbidden);
        }

        if (!OperatingSystem.IsWindows() || !PcSleep.CanSleep(out var error))
        {
            _logger.LogWarning("This PC cannot be put to sleep from the server");
            return StatusCode(StatusCodes.Status503ServiceUnavailable);
        }

        _logger.LogInformation("Sleep requested from the Sahra app");
        // Answer first, so the TV knows that it worked
        _ = Task.Run(async () =>
        {
            await Task.Delay(TimeSpan.FromSeconds(2)).ConfigureAwait(false);
            if (!PcSleep.Sleep(out var code))
            {
                _logger.LogError("Windows refused to sleep, error {Code}", code);
            }
        });
        return NoContent();
    }
}
