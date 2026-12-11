// UNINSTALL.exe: removes the app folder, shortcuts and the registry entry.
//
// Windows locks a running executable, so this program cannot delete the file
// it is running from. Three-stage pattern:
//   1. the launched copy copies itself to %TEMP% and starts the helper;
//   2. the helper deletes everything in the install folder EXCEPT
//      UNINSTALL.exe, then schedules a delayed `rmdir` (cmd) that runs a few
//      seconds later — by then this process has exited and the exe is
//      unlocked;
//   3. the delayed rmdir removes UNINSTALL.exe and the folder itself.
//
// 图形界面版：WinForms 窗口（确认页 + 进度 + 日志区），不用黑窗控制台。
// 用户数据目录 %LOCALAPPDATA%\StarStack\data 默认保留（勾选可一并删除）。
using System;
using System.Diagnostics;
using System.Drawing;
using System.IO;
using System.Threading;
using System.Windows.Forms;
using Microsoft.Win32;

class Uninstaller {
    const string RegPath = @"Software\Microsoft\Windows\CurrentVersion\Uninstall\StarStack";

    [STAThread]
    static void Main(string[] args) {
        Application.EnableVisualStyles();
        Application.SetCompatibleTextRenderingDefault(false);

        // Stage 2/3 helper: destination passed as argument.
        if (args.Length > 0 && args[0] == "helper") {
            Helper(args[1], false);
            return;
        }

        string dest = args.Length > 0 ? args[0] : null;
        if (dest == null) {
            var key = Registry.CurrentUser.OpenSubKey(RegPath, false);
            dest = (key == null ? null : key.GetValue("InstallLocation") as string);
            if (string.IsNullOrEmpty(dest))
                dest = Path.Combine(Environment.GetFolderPath(
                        Environment.SpecialFolder.LocalApplicationData), "Programs", "StarStack");
        }

        Application.Run(new UninstallForm(dest));
    }

    /// <summary>Stage 2: 删除程序文件、快捷方式、注册表项。</summary>
    public static void Helper(string dest, bool removeData) {
        try { foreach (var p in Process.GetProcessesByName("StarStack")) p.Kill(); } catch { }
        Thread.Sleep(1200);

        try {
            if (Directory.Exists(dest)) {
                foreach (var f in Directory.GetFiles(dest)) {
                    if (string.Equals(Path.GetFileName(f), "UNINSTALL.exe",
                            StringComparison.OrdinalIgnoreCase)) continue;
                    try { File.Delete(f); } catch { }
                }
                foreach (var d in Directory.GetDirectories(dest)) {
                    try { Directory.Delete(d, true); } catch { }
                }
            }
        } catch { }

        try {
            File.Delete(Path.Combine(Environment.GetFolderPath(
                    Environment.SpecialFolder.DesktopDirectory), "StarStack.lnk"));
            Directory.Delete(Path.Combine(Environment.GetFolderPath(
                    Environment.SpecialFolder.Programs), "StarStack"), true);
        } catch { }

        try {
            var uninstall = Registry.CurrentUser.OpenSubKey(
                    @"Software\Microsoft\Windows\CurrentVersion\Uninstall", true);
            if (uninstall != null) uninstall.DeleteSubKey("StarStack", true);
        } catch { }

        // 延迟删除仍被占用的 UNINSTALL.exe 与目录
        try {
            var psi = new ProcessStartInfo("cmd.exe",
                    "/c timeout /t 4 /nobreak >nul & rmdir /s /q \"" + dest + "\"");
            psi.UseShellExecute = false;
            psi.CreateNoWindow = true;
            Process.Start(psi);
        } catch { }
    }
}

class UninstallForm : Form {
    private readonly Label status = new Label();
    private readonly Label title = new Label();
    private readonly TextBox logBox = new TextBox();
    private readonly Button uninstallBtn = new Button();
    private readonly Button cancelBtn = new Button();
    private readonly CheckBox removeData = new CheckBox();
    private readonly string dest;
    private readonly string dataDir;

    public UninstallForm(string dest) {
        this.dest = dest;
        dataDir = Path.Combine(Environment.GetFolderPath(
                Environment.SpecialFolder.LocalApplicationData), "StarStack", "data");

        Text = "卸载 StarStack";
        ClientSize = new Size(560, 400);
        FormBorderStyle = FormBorderStyle.FixedDialog;
        MaximizeBox = false;
        StartPosition = FormStartPosition.CenterScreen;
        Font = new Font("Microsoft YaHei UI", 9F);

        title.Text = "确定要卸载 StarStack 吗？";
        title.AutoSize = true;
        title.Location = new Point(20, 18);
        title.Font = new Font("Microsoft YaHei UI", 11F, FontStyle.Bold);
        Controls.Add(title);

        var sub = new Label();
        sub.Text = "安装目录: " + dest;
        sub.AutoSize = true;
        sub.Location = new Point(20, 50);
        sub.ForeColor = Color.DimGray;
        Controls.Add(sub);

        removeData.Text = "同时删除用户数据（" + dataDir + "）";
        removeData.AutoSize = true;
        removeData.Location = new Point(20, 76);
        removeData.Checked = false;
        Controls.Add(removeData);

        status.Text = "等待操作…";
        status.AutoSize = true;
        status.Location = new Point(20, 104);
        Controls.Add(status);

        logBox.Multiline = true;
        logBox.ReadOnly = true;
        logBox.ScrollBars = ScrollBars.Vertical;
        logBox.Location = new Point(20, 128);
        logBox.Size = new Size(510, 200);
        logBox.Font = new Font("Consolas", 9F);
        Controls.Add(logBox);

        uninstallBtn.Text = "卸载";
        uninstallBtn.Location = new Point(20, 342);
        uninstallBtn.Size = new Size(110, 32);
        uninstallBtn.Click += (s, e) => StartUninstall();
        Controls.Add(uninstallBtn);

        cancelBtn.Text = "取消";
        cancelBtn.Location = new Point(430, 342);
        cancelBtn.Size = new Size(100, 32);
        cancelBtn.Click += (s, e) => { Application.Exit(); };
        Controls.Add(cancelBtn);

        Log("准备就绪。点击【卸载】开始。");
    }

    private void Log(string msg) {
        if (InvokeRequired) { BeginInvoke(new Action(() => Log(msg))); return; }
        logBox.AppendText(msg + Environment.NewLine);
        logBox.SelectionStart = logBox.TextLength;
        logBox.ScrollToCaret();
    }

    private void SetStatus(string msg) {
        if (InvokeRequired) { BeginInvoke(new Action(() => SetStatus(msg))); return; }
        status.Text = msg;
        Application.DoEvents();
    }

    private void StartUninstall() {
        uninstallBtn.Enabled = false;
        cancelBtn.Enabled = false;
        removeData.Enabled = false;
        title.Text = "正在卸载…";
        Log("");

        try {
            // Stage 1: copy self to %TEMP% and launch the helper.
            string self = Process.GetCurrentProcess().MainModule.FileName;
            string tmp = Path.Combine(Path.GetTempPath(), "StarStackUninstall.exe");
            Log("[1/3] 启动清理助手…");
            bool helperStarted = false;
            try {
                File.Copy(self, tmp, true);
                var psi = new ProcessStartInfo(tmp, "helper \"" + dest + "\"");
                psi.UseShellExecute = false;
                psi.CreateNoWindow = true;
                Process.Start(psi);
                helperStarted = true;
            } catch (Exception ex) {
                Log("      助手启动失败(" + ex.Message + ")，改为直接清理");
            }

            if (helperStarted) {
                // Give the helper a moment, then remove the data dir if asked.
                Thread.Sleep(2500);
                if (removeData.Checked) RemoveDataDir();
                SetStatus("卸载完成，文件正在清理…");
                Log("");
                Log("卸载完成。");
                Log("如果文件夹仍在，稍候会自动删除（Windows 正在释放文件锁）。");
            } else {
                Uninstaller.Helper(dest, removeData.Checked);
                SetStatus("卸载完成");
                Log("");
                Log("卸载完成。");
            }

            uninstallBtn.Enabled = false;
            cancelBtn.Text = "关闭";
            cancelBtn.Enabled = true;
        } catch (Exception ex) {
            SetStatus("卸载过程中出错");
            Log("错误: " + ex.Message);
            uninstallBtn.Enabled = true;
            cancelBtn.Enabled = true;
        }
    }

    private void RemoveDataDir() {
        try {
            if (Directory.Exists(dataDir)) {
                Directory.Delete(dataDir, true);
                Log("      用户数据已删除: " + dataDir);
            }
        } catch (Exception ex) {
            Log("      用户数据删除失败: " + ex.Message);
        }
    }

}
