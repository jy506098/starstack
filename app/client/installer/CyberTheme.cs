// 赛博朋克风格的界面主题：深色底 + 霓虹青/品红描边。
// 安装程序和卸载程序共用（make_installer.bat 会把它和两个 .cs 一起编译）。
using System.Drawing;
using System.Windows.Forms;

static class CyberTheme {
    // 颜色
    public static readonly Color Bg = Color.FromArgb(9, 11, 24);         // 窗口底色
    public static readonly Color Panel = Color.FromArgb(16, 20, 40);     // 面板 / 输入框底色
    public static readonly Color Cyan = Color.FromArgb(0, 229, 255);     // 霓虹青
    public static readonly Color Magenta = Color.FromArgb(255, 46, 154);  // 品红
    public static readonly Color Text = Color.FromArgb(198, 238, 255);    // 正文
    public static readonly Color Dim = Color.FromArgb(112, 140, 170);     // 次要文字

    // 字体
    public const string FontName = "Microsoft YaHei UI";
    public const string MonoFont = "Consolas";

    // ---------- 窗口 ----------

    public static void Apply(Form f) {
        f.BackColor = Bg;
        f.ForeColor = Text;
    }

    public static void StyleForm(Form f) {
        Apply(f);
        f.Padding = new Padding(1);
    }

    /// <summary>在窗口边缘画一圈霓虹发光边框。</summary>
    public static void PaintGlow(Form f, PaintEventArgs e) {
        if (f.ClientRectangle.Width <= 0) return;
        using (var pen = new Pen(Color.FromArgb(90, Cyan), 1))
        using (var glow = new Pen(Color.FromArgb(40, Magenta), 3)) {
            var r = f.ClientRectangle;
            r.Inflate(-2, -2);
            e.Graphics.DrawRectangle(glow, r);
            r.Inflate(-2, -2);
            e.Graphics.DrawRectangle(pen, r);
        }
    }

    public static void PanelBox(Panel p) {
        p.BackColor = Bg;
    }

    // ---------- 控件 ----------

    /// <summary>primary = true 是主按钮（品红），false 是次按钮（霓虹青）。</summary>
    public static void StyleButton(Button b, bool primary) {
        b.FlatStyle = FlatStyle.Flat;
        b.BackColor = Color.FromArgb(20, 26, 52);
        b.ForeColor = primary ? Magenta : Cyan;
        b.FlatAppearance.BorderSize = 1;
        b.FlatAppearance.BorderColor = primary ? Magenta : Cyan;
        b.FlatAppearance.MouseOverBackColor = Color.FromArgb(30, 44, 78);
        b.FlatAppearance.MouseDownBackColor = Color.FromArgb(12, 16, 34);
        b.UseVisualStyleBackColor = false;
        b.Cursor = Cursors.Hand;
    }

    /// <summary>普通按钮。</summary>
    public static void Button(Button b) {
        StyleButton(b, false);
    }

    /// <summary>标题标签：magenta = true 用品红，否则霓虹青。</summary>
    public static Label Title(string text, float size, bool magenta, int x, int y) {
        var l = new Label();
        l.Text = text;
        l.AutoSize = true;
        l.Location = new Point(x, y);
        l.Font = new Font(FontName, size, FontStyle.Bold);
        l.ForeColor = magenta ? Magenta : Cyan;
        l.BackColor = Color.Transparent;
        return l;
    }

    /// <summary>正文标签：dim = true 用次要颜色。</summary>
    public static Label Text1(string text, int x, int y, bool dim) {
        var l = new Label();
        l.Text = text;
        l.AutoSize = false;
        l.Size = new Size(530, 20);
        l.Location = new Point(x, y);
        l.ForeColor = dim ? Dim : Text;
        l.BackColor = Color.Transparent;
        return l;
    }

    /// <summary>多行输入/文本框。</summary>
    public static TextBox Box(int x, int y, int w, int h, bool mono) {
        var t = new TextBox();
        t.Multiline = true;
        t.ReadOnly = true;
        t.ScrollBars = ScrollBars.Vertical;
        t.Location = new Point(x, y);
        t.Size = new Size(w, h);
        t.BackColor = Panel;
        t.ForeColor = Text;
        t.BorderStyle = BorderStyle.FixedSingle;
        if (mono) t.Font = new Font(MonoFont, 9F);
        return t;
    }

    /// <summary>按钮。</summary>
    public static Button Btn(string text, int x, int y, int w, int h, bool primary) {
        var b = new Button();
        b.Text = text;
        b.Location = new Point(x, y);
        b.Size = new Size(w, h);
        StyleButton(b, primary);
        return b;
    }

    public static void Label(Label l) {
        l.ForeColor = Text;
        l.BackColor = Color.Transparent;
    }

    public static void Label(Label l, Color c) {
        l.ForeColor = c;
        l.BackColor = Color.Transparent;
    }

    public static void TextBox(TextBox t) {
        t.BackColor = Panel;
        t.ForeColor = Text;
        t.BorderStyle = BorderStyle.FixedSingle;
    }

    public static void TextBox(TextBox t, bool mono) {
        TextBox(t);
        if (mono) t.Font = new Font(MonoFont, 9F);
    }

    public static void CheckBox(CheckBox c) {
        c.ForeColor = Cyan;
        c.BackColor = Color.Transparent;
    }

    public static void Link(LinkLabel l) {
        l.LinkColor = Cyan;
        l.ActiveLinkColor = Magenta;
        l.VisitedLinkColor = Cyan;
        l.BackColor = Color.Transparent;
    }
}
