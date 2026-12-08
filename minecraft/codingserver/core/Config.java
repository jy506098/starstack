import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** 配置：core/core/config.properties，全部有默认值。 */
public class Config {
    private final Properties props = new Properties();

    public static Config load() {
        Config c = new Config();
        Path p = Path.of("core", "config.properties");
        if (Files.exists(p)) {
            try (InputStream in = Files.newInputStream(p)) {
                c.props.load(in);
            } catch (IOException ignored) {
            }
        }
        return c;
    }

    public int corePort()      { return Integer.parseInt(props.getProperty("core.port", "25580")); }
    public String coreBind()   { return props.getProperty("core.bind", "127.0.0.1"); }
    public String rconHost()   { return props.getProperty("rcon.host", "127.0.0.1"); }
    public int rconPort()      { return Integer.parseInt(props.getProperty("rcon.port", "25575")); }
    public String rconPassword(){ return props.getProperty("rcon.password", "starstack"); }

    /** MC 控制台输出编码，空 = UTF-8（Paper 26.3 的 RCON 输出就是 UTF-8）。 */
    public String rconCharset() { return props.getProperty("rcon.charset", ""); }

    public java.nio.charset.Charset charset() {
        String c = rconCharset();
        return c == null || c.isBlank()
                ? java.nio.charset.StandardCharsets.UTF_8
                : java.nio.charset.Charset.forName(c);
    }

    public String token()      { return props.getProperty("core.token", ""); }

    /** 非空 token 时，客户端首行必须带 "token=xxx " 前缀。 */
    public boolean requireToken() { return !token().isBlank(); }
}
