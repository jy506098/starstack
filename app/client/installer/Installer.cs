// INSTALL.exe = this exe + appended zip (the app-image). Self-extracts to
// %LOCALAPPDATA%\Programs\StarStack, creates shortcuts, writes the HKCU
// Uninstall entry so Settings > Apps shows "StarStack".
//
// 图形界面版：WinForms 窗口（进度条 + 状态文字 + 日志区），
// 不用黑窗控制台。安装过程中的错误直接显示在窗口里。
using System;
using System.Drawing;
using System.IO;
using System.IO.Compression;
using System.Linq;
using System.Text;
using System.Windows.Forms;

class Installer {
    [STAThread]
    static void Main() {
        Application.EnableVisualStyles();
        Application.SetCompatibleTextRenderingDefault(false);
        Application.Run(new InstallForm());
    }
}

class InstallForm : Form {
    private readonly Label status = new Label();
    private readonly Label title = new Label();
    private readonly TextBox logBox = new TextBox();
    private readonly Button closeBtn = new Button();
    private readonly ProgressBar bar = new ProgressBar();
    private readonly Button cancelBtn = new Button();
    private volatile bool cancelled = false;
    private readonly string dest;
    private readonly string dataDir;

    public InstallForm() {
        dest = Path.Combine(Environment.GetFolderPath(
                Environment.SpecialFolder.LocalApplicationData), "Programs", "StarStack");
        dataDir = Path.Combine(Environment.GetFolderPath(
                Environment.SpecialFolder.LocalApplicationData), "StarStack", "data");

        Text = "安装 StarStack";
        ClientSize = new Size(560, 420);
        FormBorderStyle = FormBorderStyle.FixedDialog;
        MaximizeBox = false;
        StartPosition = FormStartPosition.CenterScreen;
        Font = new Font("Microsoft YaHei UI", 9F);
        Icon = LoadIcon();

        title.Text = "正在安装 StarStack，请稍候…";
        title.AutoSize = true;
        title.Location = new Point(20, 18);
        title.Font = new Font("Microsoft YaHei UI", 11F, FontStyle.Bold);
        Controls.Add(title);

        status.Text = "准备中…";
        status.AutoSize = true;
        status.Location = new Point(20, 50);
        Controls.Add(status);

        bar.Location = new Point(20, 76);
        bar.Size = new Size(510, 18);
        bar.Minimum = 0;
        bar.Maximum = 100;
        Controls.Add(bar);

        logBox.Multiline = true;
        logBox.ReadOnly = true;
        logBox.ScrollBars = ScrollBars.Vertical;
        logBox.Location = new Point(20, 106);
        logBox.Size = new Size(510, 240);
        logBox.BackColor = SystemColors.Window;
        logBox.Font = new Font("Consolas", 9F);
        Controls.Add(logBox);

        cancelBtn.Text = "取消";
        cancelBtn.Location = new Point(20, 360);
        cancelBtn.Size = new Size(100, 30);
        cancelBtn.Click += (s, e) => { cancelled = true; status.Text = "正在取消…"; };
        Controls.Add(cancelBtn);

        closeBtn.Text = "关闭";
        closeBtn.Location = new Point(430, 360);
        closeBtn.Size = new Size(100, 30);
        closeBtn.Enabled = false;
        closeBtn.Click += (s, e) => { Close(); };
        Controls.Add(closeBtn);

        Shown += (s, e) => { BeginInvoke(new Action(Run)); };
    }

    private Icon LoadIcon() {
        try {
            string ico = Path.Combine(AppDomain.CurrentDomain.BaseDirectory, "icon.ico");
            if (File.Exists(ico)) return new Icon(ico);
        } catch { }
        return null;
    }

    private void Log(string msg) {
        if (InvokeRequired) { BeginInvoke(new Action(() => Log(msg))); return; }
        logBox.AppendText(msg + Environment.NewLine);
        logBox.SelectionStart = logBox.TextLength;
        logBox.ScrollToCaret();
    }

    private void SetStatus(string msg, int? percent = null) {
        if (InvokeRequired) { BeginInvoke(new Action(() => SetStatus(msg, percent))); return; }
        status.Text = msg;
        if (percent.HasValue) bar.Value = Math.Max(bar.Value, Math.Min(100, percent.Value));
        Application.DoEvents();
    }

    private void Run() {
        try {
            DoInstall();
            SetStatus("安装完成！", 100);
            title.Text = "安装成功";
            Log("");
            Log("StarStack 已安装到: " + dest);
            Log("现在可以在桌面或开始菜单中启动 StarStack。");
            cancelBtn.Enabled = false;
            closeBtn.Enabled = true;
            closeBtn.Text = "完成";
            closeBtn.Focus();
        } catch (Exception ex) {
            SetStatus("安装失败");
            title.Text = "安装失败";
            Log("");
            Log("错误: " + ex.Message);
            Log(ex.StackTrace ?? "");
            try { File.WriteAllText("install-error.txt", ex.ToString()); } catch { }
            cancelBtn.Enabled = false;
            closeBtn.Enabled = true;
            closeBtn.Text = "关闭";
        }
    }

    private void DoInstall() {
        SetStatus("正在解压程序文件…", 5);
        Log("[1/5] 解压程序文件…");
        string self = System.Reflection.Assembly.GetExecutingAssembly().Location;
        byte[] bytes = File.ReadAllBytes(self);
        int off = FindZip(bytes);
        if (off < 0) throw new Exception("安装包内没有找到程序压缩包（文件可能已损坏）");

        if (Directory.Exists(dest)) Directory.Delete(dest, true);
        Directory.CreateDirectory(dest);
        int total = 0, done = 0;
        using (var ms = new MemoryStream(bytes, off, bytes.Length - off))
        using (var zip = new ZipArchive(ms, ZipArchiveMode.Update, true)) {
            total = zip.Entries.Count;
            foreach (var e in zip.Entries) {
                if (cancelled) throw new OperationCanceledException("用户取消");
                string target = Path.Combine(dest, e.FullName);
                if (e.FullName.EndsWith("/") || e.FullName.EndsWith("\\")) {
                    Directory.CreateDirectory(target);
                    continue;
                }
                Directory.CreateDirectory(Path.GetDirectoryName(target));
                using (var src = e.Open()) using (var dst = File.Create(target)) src.CopyTo(dst);
                done++;
                SetStatus("正在解压程序文件… (" + done + "/" + total + ")", 5 + done * 40 / Math.Max(1, total));
                Application.DoEvents();
            }
        }
        Log("      已解压 " + done + " 个文件");

        SetStatus("正在准备数据目录…", 50);
        Log("[2/5] 准备数据目录…");
        Directory.CreateDirectory(Path.Combine(dataDir, "avatars"));
        Directory.CreateDirectory(Path.Combine(dataDir, "public"));
        string bundled = Path.Combine(dest, "app", "data");
        if (Directory.Exists(bundled))
            foreach (var f in Directory.GetFiles(bundled)) {
                string t = Path.Combine(dataDir, Path.GetFileName(f));
                if (!File.Exists(t)) File.Copy(f, t);
            }
        Log("      数据目录: " + dataDir);

        SetStatus("正在创建启动器与快捷方式…", 65);
        Log("[3/5] 创建启动器与快捷方式…");
        WriteLauncher();
        CreateShortcuts();
        Log("      桌面与开始菜单快捷方式已创建");

        SetStatus("正在写入注册表…", 85);
        Log("[4/5] 写入注册表（设置 → 应用 里可见）…");
        WriteRegistry();
        Log("      卸载信息已写入");

        SetStatus("完成", 100);
        Log("[5/5] 安装完成。");
    }

    /** 写带控制台的启动器：jpackage 的 app-image 没有控制台窗口，启动失败会静默退出。 */
    private void WriteLauncher() {
        try {
            string launcher = Path.Combine(dest, "启动.bat");
            File.WriteAllText(launcher,
                "@echo off\r\n" +
                "chcp 65001 > nul\r\n" +
                "title StarStack\r\n" +
                "cd /d \"" + dest + "\"\r\n" +
                "if exist \"" + Path.Combine(dest, "StarStack.exe") + "\" (\r\n" +
                "    \"" + Path.Combine(dest, "StarStack.exe") + "\"\r\n" +
                ") else (\r\n" +
                "    echo [错误] 未找到 StarStack.exe\r\n" +
                "    pause\r\n" +
                "    exit /b 1\r\n" +
                ")\r\n" +
                "echo.\r\n" +
                "echo 服务已启动。关闭本窗口会中断服务，按 Ctrl+C 可停止。\r\n" +
                "echo.\r\n" +
                "pause\r\n", Encoding.UTF8);
        } catch (Exception ex) { Log("      启动器创建失败: " + ex.Message); }
    }

    private void CreateShortcuts() {
        try {
            dynamic ws = Activator.CreateInstance(Type.GetTypeFromProgID("WScript.Shell"));
            foreach (var d in new[] {
                    Environment.GetFolderPath(Environment.SpecialFolder.DesktopDirectory),
                    Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.Programs), "StarStack") }) {
                Directory.CreateDirectory(d);
                dynamic s = ws.CreateShortcut(Path.Combine(d, "StarStack.lnk"));
                string bat = Path.Combine(dest, "启动.bat");
                s.TargetPath = File.Exists(bat) ? bat : Path.Combine(dest, "StarStack.exe");
                s.WorkingDirectory = dest;
                s.Save();
            }
        } catch (Exception ex) { Log("      快捷方式创建失败: " + ex.Message); }
    }

    private void WriteRegistry() {
        var key = Microsoft.Win32.Registry.CurrentUser.CreateSubKey(
                @"Software\Microsoft\Windows\CurrentVersion\Uninstall\StarStack", true);
        key.SetValue("DisplayName", "StarStack");
        key.SetValue("DisplayVersion", "1.0.0");
        key.SetValue("Publisher", "StarStack");
        key.SetValue("DisplayIcon", Path.Combine(dest, "StarStack.exe") + ",0");
        key.SetValue("UninstallString", "\"" + Path.Combine(dest, "UNINSTALL.exe") + "\"");
        key.SetValue("InstallLocation", dest);
        key.SetValue("NoModify", 1, Microsoft.Win32.RegistryValueKind.DWord);
        key.SetValue("NoRepair", 1, Microsoft.Win32.RegistryValueKind.DWord);
        long size = new DirectoryInfo(dest).EnumerateFiles("*", SearchOption.AllDirectories)
                .Sum(f => f.Length) / 1024;
        key.SetValue("EstimatedSize", (int)size, Microsoft.Win32.RegistryValueKind.DWord);
        key.Close();
    }

    static int FindZip(byte[] b) {
        for (int i = 0; i < b.Length - 3; i++)
            if (b[i] == 0x50 && b[i+1] == 0x4B && b[i+2] == 0x03 && b[i+3] == 0x04) return i;
        return -1;
    }
}
