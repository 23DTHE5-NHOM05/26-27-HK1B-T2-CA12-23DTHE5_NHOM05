package pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Arrays;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManagerFactory;

/** Khóa riêng nằm trên Server. Client chỉ tin chứng chỉ được cấp cho nhóm. */
public final class TlsConfig {

    private static final Path DIRECTORY = Path.of(System.getProperty("user.home"), ".nhom05");

    private TlsConfig() {
    }

    public static SSLServerSocket listen(int port) throws IOException {
        return listen(port, System.getenv("REMOTE_STORE_PASSWORD"));
    }

    /**
     * Mở cổng TLS cho Server bằng mật khẩu kho khóa truyền vào (ví dụ lấy từ
     * giao diện Server, Issue #45).
     */
    public static SSLServerSocket listen(int port, String password) throws IOException {
        return listen(null, port, password);
    }

    /**
     * Mở cổng TLS trên một địa chỉ cụ thể của máy Server (ví dụ IP LAN hoặc IP
     * Tailscale nhập trong giao diện Server, Issue #45). {@code host} rỗng hoặc
     * null nghĩa là lắng nghe trên mọi địa chỉ.
     */
    public static SSLServerSocket listen(String host, int port, String password) throws IOException {
        if (password == null || password.isBlank()) {
            throw new IOException("Cần nhập mật khẩu kho khóa server.p12");
        }
        char[] passphrase = password.toCharArray();
        try (InputStream file = Files.newInputStream(DIRECTORY.resolve("server.p12"))) {
            KeyStore keys = KeyStore.getInstance("PKCS12");
            keys.load(file, passphrase);
            KeyManagerFactory managers = KeyManagerFactory.getInstance(
                    KeyManagerFactory.getDefaultAlgorithm());
            managers.init(keys, passphrase);
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(managers.getKeyManagers(), null, null);
            if (host == null || host.isBlank()) {
                return (SSLServerSocket) context.getServerSocketFactory().createServerSocket(port);
            }
            InetAddress address = InetAddress.getByName(host.trim());
            return (SSLServerSocket) context.getServerSocketFactory()
                    .createServerSocket(port, 50, address);
        } catch (GeneralSecurityException e) {
            throw new IOException("Không thể mở khóa TLS của Server", e);
        } finally {
            Arrays.fill(passphrase, '\0');
        }
    }

    public static SSLSocket clientSocket() throws IOException {
        try (InputStream file = Files.newInputStream(DIRECTORY.resolve("server.cer"))) {
            X509Certificate certificate = (X509Certificate) CertificateFactory
                    .getInstance("X.509").generateCertificate(file);
            certificate.checkValidity();
            KeyStore trust = KeyStore.getInstance("PKCS12");
            trust.load(null, null);
            trust.setCertificateEntry("server", certificate);
            TrustManagerFactory managers = TrustManagerFactory.getInstance(
                    TrustManagerFactory.getDefaultAlgorithm());
            managers.init(trust);
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, managers.getTrustManagers(), null);
            SSLSocket socket = (SSLSocket) context.getSocketFactory().createSocket();
            var parameters = socket.getSSLParameters();
            parameters.setEndpointIdentificationAlgorithm("HTTPS");
            socket.setSSLParameters(parameters);
            return socket;
        } catch (GeneralSecurityException e) {
            throw new IOException("Không thể xác minh chứng chỉ server.cer", e);
        }
    }
}
