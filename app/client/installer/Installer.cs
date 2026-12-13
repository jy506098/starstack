// INSTALL.exe = 自解压安装器（EXE + 追加的 app-image zip）。
// 图形界面是**分步向导**：
//   第 1 步：安装协议 —— 勾选「我已阅读并同意」，其中「安装协议」是蓝色链接，
//            点击会切到另一个界面看协议全文；同意后点【下一步】
//   第 2 步：选择安装路径（默认 %LOCALAPPDATA%\Programs\StarStack），点【开始安装】
//   第 3 步：安装中（进度条 + 日志）
//   第 4 步：安装完成 —— 上面有「完成后自动运行 StarStack」选项（默认勾选），
//            勾选时点【完成】会打开客户端，没勾选就只关闭
using System;
using System.Drawing;
using System.IO;
using System.IO.Compression;
using System.Linq;
using System.Text;
using System.Windows.Forms;

class Installer {
    [STAThread]
    static void Main(string[] args) {
        // 无人值守安装：INSTALL.exe /silent [/path="D:\StarStack"]
        // 图形界面下必须先勾选协议才能安装，命令行模式视为已同意。
        string silentPath = null;
        bool silent = false;
        for (int i = 0; i < args.Length; i++) {
            string a = args[i];
            if (a.Equals("/silent", StringComparison.OrdinalIgnoreCase)
                    || a.Equals("-silent", StringComparison.OrdinalIgnoreCase)) {
                silent = true;
            } else if (a.StartsWith("/path=", StringComparison.OrdinalIgnoreCase)) {
                silentPath = a.Substring(6).Trim('"');
            }
        }
        if (silent) {
            try {
                new InstallForm(silentPath).RunSilent();
                return;
            } catch (Exception ex) {
                Console.Error.WriteLine("安装失败: " + ex);
                Environment.Exit(1);
            }
        }

        Application.EnableVisualStyles();
        Application.SetCompatibleTextRenderingDefault(false);
        Application.Run(new InstallForm());
    }
}

class InstallForm : Form {
    // 向导页面
    private const int STEP_AGREE = 0;   // 1. 协议勾选
    private const int STEP_PATH = 1;     // 2. 安装路径
    private const int STEP_INSTALL = 2;  // 3. 安装中
    private const int STEP_DONE = 3;     // 4. 完成
    private const int STEP_LICENSE = 4;  // 协议全文（从第 1 步点蓝色链接进来）

    private readonly Panel[] pages = new Panel[5];
    private int step = STEP_AGREE;
    private int licenseReturnStep = STEP_AGREE;

    private readonly Label status = new Label();
    private readonly Label title = new Label();
    private readonly TextBox logBox = new TextBox();
    private readonly ProgressBar bar = new ProgressBar();
    private readonly Button cancelBtn = new Button();
    private readonly Button nextBtn = new Button();
    private readonly Button backBtn = new Button();
    private readonly Button installBtn = new Button();
    private readonly Button finishBtn = new Button();
    private readonly CheckBox agreeBox = new CheckBox();
    private readonly LinkLabel licenseLink = new LinkLabel();
    private readonly TextBox pathBox = new TextBox();
    private readonly Button browseBtn = new Button();
    private readonly CheckBox runBox = new CheckBox();
    private volatile bool cancelled = false;
    private readonly bool silentMode;
    private string dest;
    private readonly string dataDir;

    private const string AGREEMENT = @"StarStack 客户端安装协议

一、软件内容
    本程序安装 StarStack 桌面客户端（含本地服务端组件、静态页面与数据文件）。

二、数据存放
    安装后用户数据存放于 %LOCALAPPDATA%\StarStack\data，
    卸载时默认保留该目录；如需一并删除，可在卸载程序中勾选。

三、许可
    安装即表示你已阅读并同意上述说明。软件按现状提供，
    不对因使用或数据丢失造成的间接损失承担责任。

四、卸载
    通过“设置 → 应用 → StarStack → 卸载”或安装目录中的 UNINSTALL.exe 卸载。";

    public InstallForm() : this(null) { }

    public InstallForm(string silentPath) {
        silentMode = silentPath != null;
        dest = silentPath;
        if (string.IsNullOrEmpty(dest)) {
            dest = Path.Combine(Environment.GetFolderPath(
                    Environment.SpecialFolder.LocalApplicationData), "Programs", "StarStack");
        }
        dataDir = Path.Combine(Environment.GetFolderPath(
                Environment.SpecialFolder.LocalApplicationData), "StarStack", "data");

        Text = "安装 StarStack";
        ClientSize = new Size(580, 470);
        FormBorderStyle = FormBorderStyle.FixedDialog;
        MaximizeBox = false;
        StartPosition = FormStartPosition.CenterScreen;
        Icon = LoadIcon();
        CyberTheme.StyleForm(this);
        this.Paint += (s, e) => CyberTheme.PaintGlow(this, e);

        for (int i = 0; i < pages.Length; i++) {
            pages[i] = new Panel();
            CyberTheme.PanelBox(pages[i]);
            pages[i].Dock = DockStyle.Fill;
            pages[i].BackColor = CyberTheme.Bg;
            pages[i].Visible = false;
            Controls.Add(pages[i]);
        }

        BuildAgreePage();
        BuildPathPage();
        BuildInstallPage();
        BuildDonePage();
        BuildLicensePage();

        title.Text = "STARSTACK 客户端安装程序";
        title.AutoSize = true;
        title.Location = new Point(20, 14);
        title.Font = new Font(CyberTheme.FontName, 12F, FontStyle.Bold);
        title.ForeColor = CyberTheme.Cyan;
        Controls.Add(title);

        status.Text = "请先阅读并同意安装协议";
        status.AutoSize = true;
        status.Location = new Point(20, 430);
        status.ForeColor = CyberTheme.Magenta;
        Controls.Add(status);

        cancelBtn.Text = "取消";
        cancelBtn.Location = new Point(20, 452);
        cancelBtn.Size = new Size(100, 30);
        CyberTheme.StyleButton(cancelBtn, false);
        cancelBtn.Click += (s, e) => {
            if (step == STEP_INSTALL) { cancelled = true; status.Text = "正在取消…"; }
            else Application.Exit();
        };
        CyberTheme.Button(cancelBtn);
        Controls.Add(cancelBtn);

        backBtn.Text = "上一步";
        backBtn.Location = new Point(300, 452);
        backBtn.Size = new Size(100, 30);
        CyberTheme.StyleButton(backBtn, false);
        backBtn.Visible = false;
        backBtn.Click += (s, e) => ShowStep(step - 1);
        CyberTheme.Button(backBtn);
        Controls.Add(backBtn);

        nextBtn.Text = "下一步";
        nextBtn.Location = new Point(450, 452);
        nextBtn.Size = new Size(100, 30);
        CyberTheme.StyleButton(nextBtn, true);
        nextBtn.Click += (s, e) => Next();
        CyberTheme.Button(nextBtn);
        Controls.Add(nextBtn);

        installBtn.Text = "开始安装";
        installBtn.Location = new Point(450, 452);
        installBtn.Size = new Size(100, 30);
        CyberTheme.StyleButton(installBtn, true);
        installBtn.Visible = false;
        installBtn.Click += (s, e) => StartInstall();
        CyberTheme.Button(installBtn);
        Controls.Add(installBtn);

        finishBtn.Text = "完成";
        finishBtn.Location = new Point(450, 452);
        finishBtn.Size = new Size(100, 30);
        CyberTheme.StyleButton(finishBtn, true);
        finishBtn.Visible = false;
        finishBtn.Click += (s, e) => Finish();
        CyberTheme.Button(finishBtn);
        Controls.Add(finishBtn);

        // Dock=Fill 的页面是最后加的，会盖住上面这些控件 —— 提到最前
        title.BringToFront();
        status.BringToFront();
        cancelBtn.BringToFront();
        backBtn.BringToFront();
        nextBtn.BringToFront();
        installBtn.BringToFront();
        finishBtn.BringToFront();

        ShowStep(STEP_AGREE);
        Log("准备就绪。同意协议并确认安装路径后开始安装。");
    }

    // ---------- 第 1 步：协议 ----------

    private void BuildAgreePage() {
        Panel p = pages[STEP_AGREE];

        var desc = CyberTheme.Text1("请阅读并同意安装协议，勾选后可以点击【下一步】继续。", 20, 46, false);
        p.Controls.Add(desc);

        var summary = new Label();
        summary.Text = "安装内容：StarStack 桌面客户端（本地服务端组件、静态页面与数据文件）\r\n"
                     + "数据位置：%LOCALAPPDATA%\\StarStack\\data（卸载时默认保留）\r\n"
                     + "卸载方式：设置 → 应用 → StarStack → 卸载";
        summary.AutoSize = false;
        summary.Size = new Size(530, 70);
        summary.Location = new Point(20, 74);
        summary.ForeColor = CyberTheme.Dim;
        p.Controls.Add(summary);

        agreeBox.Text = "我已阅读并同意";
        agreeBox.AutoSize = true;
        agreeBox.Location = new Point(20, 160);
        agreeBox.ForeColor = CyberTheme.Text;
        agreeBox.Checked = false;
        CyberTheme.CheckBox(agreeBox);
        agreeBox.CheckedChanged += (s, e) => {
            nextBtn.Enabled = agreeBox.Checked;
            status.Text = agreeBox.Checked ? "已同意协议，可以点【下一步】" : "请先阅读并同意安装协议";
        };
        p.Controls.Add(agreeBox);

        // 「安装协议」是蓝色可点的 —— 点它切到协议全文界面
        licenseLink.Text = "安装协议";
        licenseLink.AutoSize = true;
        licenseLink.Location = new Point(118, 163);
        licenseLink.LinkColor = CyberTheme.Cyan;
        licenseLink.ActiveLinkColor = CyberTheme.Magenta;
        licenseLink.VisitedLinkColor = CyberTheme.Cyan;
        licenseLink.BackColor = CyberTheme.Bg;
        licenseLink.LinkClicked += (s, e) => {
            licenseReturnStep = step;
            ShowStep(STEP_LICENSE);
        };
        p.Controls.Add(licenseLink);
    }

    // ---------- 协议全文界面 ----------

    private void BuildLicensePage() {
        Panel p = pages[STEP_LICENSE];

        var head = CyberTheme.Title("STARSTACK 客户端安装协议（全文）", 10, true, 20, 46);
        p.Controls.Add(head);

        var text = CyberTheme.Box(20, 72, 530, 330, true);
        text.ScrollBars = ScrollBars.Vertical;
        text.Text = AGREEMENT.Replace("\n", "\r\n");
        p.Controls.Add(text);

        var back = CyberTheme.Btn("返回", 450, 412, 100, 28, false);
        back.Text = "返回";
        back.Click += (s, e) => ShowStep(licenseReturnStep);
        CyberTheme.Button(back);
        p.Controls.Add(back);
    }

    // ---------- 第 2 步：路径 ----------

    private void BuildPathPage() {
        Panel p = pages[STEP_PATH];

        var lab = CyberTheme.Text1("选择安装路径（可以直接修改下面的路径）", 20, 50, false);
        p.Controls.Add(lab);

        pathBox.Location = new Point(20, 76);
        pathBox.Size = new Size(440, 23);
        pathBox.Text = dest;
        pathBox.BackColor = CyberTheme.Panel;
        pathBox.ForeColor = CyberTheme.Text;
        pathBox.BorderStyle = BorderStyle.FixedSingle;
        p.Controls.Add(pathBox);

        browseBtn.Text = "浏览...";
        browseBtn.Location = new Point(470, 75);
        browseBtn.Size = new Size(80, 25);
        CyberTheme.StyleButton(browseBtn, false);
        browseBtn.Click += (s, e) => BrowsePath();
        CyberTheme.Button(browseBtn);
        p.Controls.Add(browseBtn);

        var note = new Label();
        note.Text = "提示：安装目录会写入程序文件；用户数据单独存放在 %LOCALAPPDATA%\\StarStack\\data，\r\n"
                  + "卸载程序默认保留该目录。";
        note.AutoSize = false;
        note.Size = new Size(530, 40);
        note.Location = new Point(20, 112);
        note.ForeColor = CyberTheme.Dim;
        p.Controls.Add(note);
    }

    // ---------- 第 3 步：安装中 ----------

    private void BuildInstallPage() {
        Panel p = pages[STEP_INSTALL];

        bar.Location = new Point(20, 50);
        bar.Size = new Size(530, 18);
        bar.ForeColor = CyberTheme.Cyan;
        bar.BackColor = CyberTheme.Panel;
        p.Controls.Add(bar);

        logBox.Multiline = true;
        logBox.ReadOnly = true;
        logBox.ScrollBars = ScrollBars.Vertical;
        logBox.Location = new Point(20, 76);
        logBox.Size = new Size(530, 330);
        logBox.BackColor = CyberTheme.Panel;
        logBox.ForeColor = CyberTheme.Text;
        logBox.BorderStyle = BorderStyle.FixedSingle;
        logBox.Font = new Font(CyberTheme.MonoFont, 9F);
        p.Controls.Add(logBox);
    }

    // ---------- 第 4 步：完成 ----------

    private void BuildDonePage() {
        Panel p = pages[STEP_DONE];

        var ok = CyberTheme.Title(">> 安装完成！", 12, false, 20, 52);
        p.Controls.Add(ok);

        var where = CyberTheme.Text1("安装位置：" + dest, 20, 84, true);
        p.Controls.Add(where);

        runBox.Text = "完成后自动运行 StarStack";
        runBox.AutoSize = true;
        runBox.Location = new Point(20, 118);
        runBox.ForeColor = CyberTheme.Text;
        runBox.BackColor = CyberTheme.Bg;
        runBox.Checked = true;      // 默认勾选
        CyberTheme.CheckBox(runBox);
        p.Controls.Add(runBox);

        var tip = CyberTheme.Text1("勾选时点【完成】会直接打开客户端；不勾选就只关闭安装程序。", 20, 144, true);
        p.Controls.Add(tip);
    }

    // ---------- 页面切换 ----------

    private void ShowStep(int s) {
        step = s;
        for (int i = 0; i < pages.Length; i++) pages[i].Visible = (i == s);

        nextBtn.Visible = (s == STEP_AGREE);
        backBtn.Visible = (s == STEP_PATH || s == STEP_LICENSE);
        installBtn.Visible = (s == STEP_PATH);
        finishBtn.Visible = (s == STEP_DONE);
        cancelBtn.Visible = (s != STEP_DONE);

        if (s == STEP_AGREE) {
            nextBtn.Enabled = agreeBox.Checked;
            status.Text = agreeBox.Checked ? "已同意协议，可以点【下一步】" : "请先阅读并同意安装协议";
        } else if (s == STEP_PATH) {
            status.Text = "确认安装路径后点【开始安装】";
        } else if (s == STEP_INSTALL) {
            status.Text = "正在安装…";
        } else if (s == STEP_DONE) {
            status.Text = "安装完成";
        }
    }

    private void Next() {
        if (step == STEP_AGREE) {
            if (!agreeBox.Checked) return;
            ShowStep(STEP_PATH);
        }
    }

    private void Finish() {
        if (runBox.Checked) {
            try {
                System.Diagnostics.Process.Start(new System.Diagnostics.ProcessStartInfo {
                    FileName = Path.Combine(dest, "StarStack.exe"),
                    WorkingDirectory = dest,
                    UseShellExecute = true,
                });
            } catch (Exception ex) {
                Log("自动启动失败: " + ex.Message);
            }
        }
        Application.Exit();
    }

    private void BrowsePath() {
        using (var dlg = new FolderBrowserDialog()) {
            dlg.Description = "选择 StarStack 的安装目录";
            dlg.SelectedPath = pathBox.Text;
            dlg.ShowNewFolderButton = true;
            if (dlg.ShowDialog() == DialogResult.OK) pathBox.Text = dlg.SelectedPath;
        }
    }

    private Icon LoadIcon() {
        // 注意：不要用 Icon.ExtractAssociatedIcon —— 安装包本身 100MB+，
        // 从 exe 里取图标资源会卡住不返回。直接读同目录的 icon.ico。
        try {
            string ico = Path.Combine(AppDomain.CurrentDomain.BaseDirectory, "icon.ico");
            if (File.Exists(ico)) return new Icon(ico);
        } catch { }
        return null;
    }

    private void Log(string msg) {
        // 同时写到临时目录的日志文件，出错时能查（GUI 里的日志关掉就没了）
        try {
            File.AppendAllText(Path.Combine(Path.GetTempPath(), "starstack-install.log"),
                DateTime.Now.ToString("HH:mm:ss") + " " + msg + Environment.NewLine);
        } catch { }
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

    public void RunSilent() {
        try {
            DoInstall();
            Console.WriteLine("安装完成: " + dest);
        } catch (Exception ex) {
            try { File.AppendAllText(Path.Combine(Path.GetTempPath(), "starstack-install.log"),
                DateTime.Now.ToString("HH:mm:ss") + " 安装失败: " + ex + Environment.NewLine); } catch { }
            Console.Error.WriteLine("安装失败: " + ex);
            Console.Out.Flush();
            Environment.Exit(1);
        }
        finally {
        }
    }

    private void StartInstall() {
        ShowStep(STEP_INSTALL);
        installBtn.Enabled = false;
        agreeBox.Enabled = false;
        browseBtn.Enabled = false;
        pathBox.Enabled = false;
        cancelBtn.Enabled = false;
        title.Text = "正在安装 StarStack，请稍候…";

        // 以用户在路径框里填的为准（默认就是 %LOCALAPPDATA%\Programs\StarStack）
        string chosen = (pathBox.Text ?? "").Trim();
        if (chosen.Length > 0) dest = chosen;

        Log("");
        Log("安装路径: " + dest);
        try {
            DoInstall();
            SetStatus("安装完成！", 100);
            title.Text = "安装成功";
            Log("");
            Log("StarStack 已安装到: " + dest);
            Log("现在可以在桌面或开始菜单中启动 StarStack。");
            cancelBtn.Enabled = false;
            ShowStep(STEP_DONE);
            finishBtn.Focus();
        } catch (Exception ex) {
            SetStatus("安装失败");
            title.Text = "安装失败";
            Log("");
            Log("错误: " + ex.Message);
            Log(ex.StackTrace ?? "");
            try { File.WriteAllText("install-error.txt", ex.ToString()); } catch { }
            cancelBtn.Enabled = false;
            installBtn.Visible = false;
            nextBtn.Visible = false;
            finishBtn.Visible = true;
            finishBtn.Text = "关闭";
        }
    }

    private void DoInstall() {
        dest = pathBox.Text.Trim();
        if (dest.Length == 0) throw new Exception("安装路径不能为空");
        if (dest.EndsWith("\\")) dest = dest.Substring(0, dest.Length - 1);

        SetStatus("正在解压程序文件…", 5);
        Log("[1/5] 解压程序文件…");
        string self = System.Reflection.Assembly.GetExecutingAssembly().Location;
        byte[] bytes = File.ReadAllBytes(self);
        int off = FindZip(bytes);
        if (off < 0) throw new Exception("安装包内没有找到程序压缩包（文件可能已损坏）");

        // 正在运行的旧版程序会锁住 app\ 下的文件（.jpackage.xml 等），
        // 导致解压时 UnauthorizedAccessException —— 先把它停掉。
        StopRunningInstance();

        if (Directory.Exists(dest)) ForceDeleteDirectory(dest);
        EnsureDirectory(dest);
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
                EnsureDirectory(Path.GetDirectoryName(target));
                // 目标可能是上一版留下的只读文件，先清属性删掉再写
                if (File.Exists(target)) {
                    try { File.SetAttributes(target, FileAttributes.Normal); File.Delete(target); } catch { }
                }
                WriteWithRetry(e, target);
                done++;
                SetStatus("正在解压程序文件… (" + done + "/" + total + ")", 5 + done * 40 / Math.Max(1, total));
                Application.DoEvents();
            }
        }
        Log("      已解压 " + done + " 个文件");

        SetStatus("正在准备数据目录…", 50);
        Log("[2/5] 准备数据目录…");
        EnsureDirectory(Path.Combine(dataDir, "avatars"));
        EnsureDirectory(Path.Combine(dataDir, "public"));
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
                ")\r\n", Encoding.UTF8);
        } catch (Exception ex) { Log("      启动器创建失败: " + ex.Message); }
    }

    private void CreateShortcuts() {
        dynamic ws = null;
        try {
            ws = Activator.CreateInstance(Type.GetTypeFromProgID("WScript.Shell"));
        } catch (Exception ex) {
            Log("      无法创建快捷方式（WScript）: " + ex.Message);
            return;
        }

        // 直接指向 StarStack.exe：GUI 程序，不会弹黑色控制台窗口
        string exe = Path.Combine(dest, "StarStack.exe");
        // 图标用 icon.png（应用自己的图标）
        string icon = Path.Combine(dest, "app", "icon.png");
        if (!File.Exists(icon)) icon = Path.Combine(dest, "icon.ico");

        foreach (var d in new[] {
                Environment.GetFolderPath(Environment.SpecialFolder.DesktopDirectory),
                Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.Programs), "StarStack") }) {
            try {
                Directory.CreateDirectory(d);
                string lnk = Path.Combine(d, "StarStack.lnk");
                dynamic s = ws.CreateShortcut(lnk);
                s.TargetPath = exe;
                s.WorkingDirectory = dest;
                if (File.Exists(icon)) s.IconLocation = icon + ",0";
                s.Description = "StarStack";
                s.Save();
                Log("      快捷方式: " + lnk);
            } catch (Exception ex) {
                // 一个失败不影响另一个
                Log("      快捷方式创建失败 (" + d + "): " + ex.Message);
            }
        }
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

    /// <summary>
    /// 建目录，带重试。
    ///
    /// 刚删掉的目录在 Windows 上可能还处于 "delete pending" 状态（有句柄没释放，
    /// 比如索引器或刚被杀掉的进程），这时同名目录会报 UnauthorizedAccessException，
    /// 稍等一会就恢复，所以重试几次。
    /// </summary>
    [System.Runtime.InteropServices.DllImport("kernel32.dll", CharSet = System.Runtime.InteropServices.CharSet.Unicode, SetLastError = true)]
    static extern bool CreateDirectoryW(string path, IntPtr securityAttributes);

    /// <summary>
    /// 建目录。
    ///
    /// 用 Win32 的 CreateDirectoryW 而不是 Directory.CreateDirectory：
    /// 后者会带 ACL 处理，在这台机器上会卡住不返回（访问 %LOCALAPPDATA%\Programs
    /// 时必现），而且被杀毒软件扫到时同样会长时间阻塞。
    /// </summary>
    static void EnsureDirectory(string path) {
        for (int i = 0; i < 30; i++) {
            try {
                if (Directory.Exists(path)) return;
                if (CreateDirectoryW(path, IntPtr.Zero)) return;
                if (Directory.Exists(path)) return;
                throw new IOException("CreateDirectory failed: " + path + " (win32="
                    + System.Runtime.InteropServices.Marshal.GetLastWin32Error() + ")");
            } catch (Exception ex) {
                try { File.AppendAllText(Path.Combine(Path.GetTempPath(), "starstack-install.log"),
                    DateTime.Now.ToString("HH:mm:ss") + " 建目录失败(" + (i + 1) + "): " + ex.Message + Environment.NewLine); } catch { }
                if (i == 29) throw new Exception("无法创建目录: " + path + " (" + ex.Message + ")", ex);
                System.Threading.Thread.Sleep(1000);
            }
        }
    }

    /// <summary>写文件，带重试（同上，删除挂起期间会拒绝访问）。</summary>
    static void WriteWithRetry(ZipArchiveEntry entry, string target) {
        for (int i = 0; i < 30; i++) {
            try {
                using (var src = entry.Open())
                using (var dst = File.Create(target)) src.CopyTo(dst);
                return;
            } catch (Exception) {
                if (i == 29) throw;
                System.Threading.Thread.Sleep(1000);
            }
        }
    }

    /// <summary>停掉正在运行的 StarStack（app-image 的启动器进程名就是 StarStack）。</summary>
    static void StopRunningInstance() {
        try {
            foreach (var p in System.Diagnostics.Process.GetProcessesByName("StarStack")) {
                try { p.Kill(); } catch { }
            }
        } catch { }
        // 必须等进程真的退出：JVM 退出前会一直占着 app\ 下的文件句柄，
        // 立刻解压会报 UnauthorizedAccessException。
        for (int i = 0; i < 60; i++) {
            try {
                if (System.Diagnostics.Process.GetProcessesByName("StarStack").Length == 0) break;
            } catch { break; }
            System.Threading.Thread.Sleep(250);
        }
        System.Threading.Thread.Sleep(500);
    }

    /// <summary>
    /// 删除目录前先去掉只读属性。
    ///
    /// jpackage 打出来的 app-image 里 .jpackage.xml、runtime\** 等文件是只读的，
    /// 直接 Directory.Delete 会抛 UnauthorizedAccessException（安装中断、
    /// 快捷方式也没建出来）。
    /// </summary>
    void ForceDeleteDirectory(string dir) {
        try {
            foreach (var f in Directory.GetFiles(dir, "*", SearchOption.AllDirectories))
                try { File.SetAttributes(f, FileAttributes.Normal); } catch { }
            foreach (var d in Directory.GetDirectories(dir, "*", SearchOption.AllDirectories))
                try { File.SetAttributes(d, FileAttributes.Normal); } catch { }
            try { File.SetAttributes(dir, FileAttributes.Normal); } catch { }
            Directory.Delete(dir, true);
        } catch (Exception ex) {
            Log("      删除旧目录失败: " + ex.Message + "（尝试逐项删除）");
            try {
                foreach (var f in Directory.GetFiles(dir, "*", SearchOption.AllDirectories))
                    try { File.SetAttributes(f, FileAttributes.Normal); File.Delete(f); } catch { }
                foreach (var d in Directory.GetDirectories(dir, "*", SearchOption.AllDirectories))
                    try { Directory.Delete(d, true); } catch { }
                Directory.Delete(dir, true);
            } catch { }
        }
    }
}
