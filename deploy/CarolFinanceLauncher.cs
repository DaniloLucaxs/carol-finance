using System;
using System.Diagnostics;
using System.IO;

// Executável gráfico sem janela. O agendador acompanha o resultado do processo.
internal static class CarolFinanceLauncher
{
    public static int Main()
    {
        string pasta = AppDomain.CurrentDomain.BaseDirectory;
        var inicio = new ProcessStartInfo
        {
            FileName = Path.Combine(Environment.SystemDirectory, @"WindowsPowerShell\v1.0\powershell.exe"),
            WorkingDirectory = pasta,
            UseShellExecute = false,
            CreateNoWindow = true,
            Arguments = "-NoProfile -NonInteractive -File \"" + Path.Combine(pasta, "executar-windows.ps1") + "\""
        };
        try
        {
            using (var bot = Process.Start(inicio))
            {
                bot.WaitForExit();
                return bot.ExitCode;
            }
        }
        catch (System.ComponentModel.Win32Exception)
        {
            return 1;
        }
    }
}
