using System;
using System.Runtime.InteropServices;

namespace Sahra.Power;

/// <summary>Ordinary Windows sleep (S3). Never hibernates, never forces, keeps wake devices working.</summary>
internal static class PcSleep
{
    private const uint TokenAdjustPrivileges = 0x20;
    private const uint TokenQuery = 0x8;
    private const uint PrivilegeEnabled = 0x2;

    /// <summary>Turns on the shutdown privilege, which Windows needs for a sleep request.</summary>
    public static bool CanSleep(out int error)
    {
        error = 0;
        if (!IsPwrSuspendAllowed())
        {
            return false;
        }

        if (!OpenProcessToken(GetCurrentProcess(), TokenAdjustPrivileges | TokenQuery, out var token))
        {
            error = Marshal.GetLastPInvokeError();
            return false;
        }

        try
        {
            var privileges = new TokenPrivileges { Count = 1, Attributes = PrivilegeEnabled };
            if (!LookupPrivilegeValueW(null, "SeShutdownPrivilege", out privileges.Luid))
            {
                error = Marshal.GetLastPInvokeError();
                return false;
            }

            // Succeeds even when the account lacks the privilege: the error code tells
            var adjusted = AdjustTokenPrivileges(token, false, ref privileges, 0, IntPtr.Zero, IntPtr.Zero);
            error = Marshal.GetLastPInvokeError();
            return adjusted && error == 0;
        }
        finally
        {
            CloseHandle(token);
        }
    }

    public static bool Sleep(out int error)
    {
        var ok = SetSuspendState(false, false, false);
        error = ok ? 0 : Marshal.GetLastPInvokeError();
        return ok;
    }

    [StructLayout(LayoutKind.Sequential, Pack = 4)]
    private struct TokenPrivileges
    {
        public uint Count;
        public long Luid;
        public uint Attributes;
    }

    [DllImport("powrprof.dll")]
    [return: MarshalAs(UnmanagedType.U1)]
    private static extern bool IsPwrSuspendAllowed();

    [DllImport("powrprof.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.U1)]
    private static extern bool SetSuspendState(
        [MarshalAs(UnmanagedType.U1)] bool hibernate,
        [MarshalAs(UnmanagedType.U1)] bool force,
        [MarshalAs(UnmanagedType.U1)] bool wakeupEventsDisabled);

    [DllImport("kernel32.dll")]
    private static extern IntPtr GetCurrentProcess();

    [DllImport("kernel32.dll")]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool CloseHandle(IntPtr handle);

    [DllImport("advapi32.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool OpenProcessToken(IntPtr process, uint access, out IntPtr token);

    [DllImport("advapi32.dll", SetLastError = true, CharSet = CharSet.Unicode)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool LookupPrivilegeValueW(string? system, string name, out long luid);

    [DllImport("advapi32.dll", SetLastError = true)]
    [return: MarshalAs(UnmanagedType.Bool)]
    private static extern bool AdjustTokenPrivileges(
        IntPtr token,
        [MarshalAs(UnmanagedType.Bool)] bool disableAll,
        ref TokenPrivileges state,
        uint length,
        IntPtr previous,
        IntPtr returnLength);
}
