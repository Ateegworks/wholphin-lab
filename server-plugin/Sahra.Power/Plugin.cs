using System;
using MediaBrowser.Common.Configuration;
using MediaBrowser.Common.Plugins;
using MediaBrowser.Model.Plugins;
using MediaBrowser.Model.Serialization;

namespace Sahra.Power;

/// <summary>Lets the Sahra TV app put this PC to sleep. Nothing runs until the app asks.</summary>
public sealed class Plugin : BasePlugin<BasePluginConfiguration>
{
    public Plugin(IApplicationPaths paths, IXmlSerializer serializer)
        : base(paths, serializer)
    {
    }

    public override string Name => "Sahra PC";

    public override string Description => "Adds the Sleep PC button of the Sahra TV app.";

    public override Guid Id => Guid.Parse("b2f6a3de-7c1b-4b0e-9a55-3f0f4c7d8e21");
}
