/*****************************************************************
* Autor..............: Iury Ramos Sodre
* Matricula..........: 202310440
* Nome...............: CompartilharArquivos
* Funcao.............: Servidor HTTP leve para compartilhar os arquivos do
*                      projeto na rede local via IP (navegador ou download .zip).
*
* Compilacao.........: javac -encoding UTF-8 CompartilharArquivos.java
* Execucao...........: java CompartilharArquivos [porta]   (padrao: 8080)
*****************************************************************/

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Compartilha os arquivos do projeto na rede local via HTTP (sem precisar de Admin).
 * Permite baixar o projeto inteiro em {@code /eden_p2p.zip} ou qualquer arquivo individual.
 */
public class CompartilharArquivos {

  private static final int PORTA_PADRAO = 8080;
  private static final Path RAIZ = Paths.get(".").toAbsolutePath().normalize();

  public static void main(String[] args) throws Exception {
    System.setProperty("java.net.preferIPv4Stack", "true");

    int porta = PORTA_PADRAO;
    if (args.length >= 1) {
      try {
        porta = Integer.parseInt(args[0].trim());
      } catch (NumberFormatException ignored) {
      }
    }

    HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", porta), 0);
    server.createContext("/", CompartilharArquivos::tratarRequisicao);
    server.setExecutor(null);
    server.start();

    List<String> ips = listarIpsLocais();
    System.out.println("====================================================================");
    System.out.println("   E.D.E.N. P2P - COMPARTILHAMENTO DE ARQUIVOS NA REDE LOCAL (IP)   ");
    System.out.println("====================================================================");
    System.out.println(" Pasta compartilhada: " + RAIZ);
    System.out.println("\n Acesse pelo navegador de outra maquina na mesma rede:");
    if (ips.isEmpty()) {
      System.out.println("   -> http://127.0.0.1:" + porta + "/");
    } else {
      for (String ip : ips) {
        System.out.println("   -> http://" + ip + ":" + porta + "/");
        System.out.println("      (ZIP direto: http://" + ip + ":" + porta + "/eden_p2p.zip)");
      }
    }
    System.out.println("\n [DICA] Se o Windows Firewall pedir permissao, clique em 'Permitir acesso'.");
    System.out.println(" Pressione Ctrl+C para encerrar o compartilhamento.");
    System.out.println("====================================================================\n");
  }

  private static void tratarRequisicao(HttpExchange ex) throws IOException {
    String ipCliente = ex.getRemoteAddress().getAddress().getHostAddress();
    String rawPath = ex.getRequestURI().getRawPath();
    String caminho = URLDecoder.decode(rawPath, "UTF-8");

    if ("/".equals(caminho) || "/index.html".equalsIgnoreCase(caminho)) {
      enviarPaginaInicial(ex);
      System.out.println("[ACESSO] " + ipCliente + " abriu a pagina principal");
      return;
    }

    if ("/eden_p2p.zip".equalsIgnoreCase(caminho)) {
      byte[] zipBytes = gerarZipProjeto();
      ex.getResponseHeaders().set("Content-Type", "application/zip");
      ex.getResponseHeaders().set("Content-Disposition", "attachment; filename=\"eden_p2p.zip\"");
      ex.sendResponseHeaders(200, zipBytes.length);
      try (OutputStream os = ex.getResponseBody()) {
        os.write(zipBytes);
      }
      System.out.printf("[DOWNLOAD] %s baixou /eden_p2p.zip (%.1f KB)%n", ipCliente, zipBytes.length / 1024.0);
      return;
    }

    // Download de arquivo individual (com protecao contra path traversal)
    String relativo = caminho.startsWith("/") ? caminho.substring(1) : caminho;
    Path alvo = RAIZ.resolve(relativo).normalize();
    if (!alvo.startsWith(RAIZ) || !Files.isRegularFile(alvo) || deveIgnorar(RAIZ.relativize(alvo))) {
      byte[] msg = "404 - Arquivo nao encontrado.".getBytes(StandardCharsets.UTF_8);
      ex.sendResponseHeaders(404, msg.length);
      try (OutputStream os = ex.getResponseBody()) {
        os.write(msg);
      }
      return;
    }

    byte[] dados = Files.readAllBytes(alvo);
    String nomeArq = alvo.getFileName().toString();
    ex.getResponseHeaders().set("Content-Type", "application/octet-stream");
    ex.getResponseHeaders().set("Content-Disposition", "attachment; filename=\"" + nomeArq + "\"");
    ex.sendResponseHeaders(200, dados.length);
    try (OutputStream os = ex.getResponseBody()) {
      os.write(dados);
    }
    System.out.printf("[DOWNLOAD] %s baixou /%s (%.1f KB)%n", ipCliente, relativo, dados.length / 1024.0);
  }

  private static void enviarPaginaInicial(HttpExchange ex) throws IOException {
    List<Path> arquivos = listarArquivosCompartilhaveis();
    StringBuilder html = new StringBuilder();
    html.append("<!DOCTYPE html><html lang=\"pt-BR\"><head><meta charset=\"UTF-8\">");
    html.append("<title>E.D.E.N. P2P - Arquivos do Trabalho</title>");
    html.append("<style>");
    html.append("body{font-family:Segoe UI,sans-serif;background:#1a1e0b;color:#e5e8d7;margin:0;padding:30px;}");
    html.append(".card{max-width:760px;margin:auto;background:#232d0f;border:2px solid #8a9b3a;border-radius:14px;padding:24px;}");
    html.append("h1{color:#c9d873;margin-top:0;}");
    html.append(".btn{display:inline-block;background:#c9d873;color:#1a1e0b;font-weight:bold;text-decoration:none;padding:12px 22px;border-radius:20px;margin:10px 0 20px;}");
    html.append(".btn:hover{background:#d8e87d;}");
    html.append("ul{list-style:none;padding:0;}");
    html.append("li{padding:8px 10px;border-bottom:1px solid #3f4a23;display:flex;justify-content:space-between;}");
    html.append("a.arq{color:#d8e87d;text-decoration:none;font-family:Consolas,monospace;}");
    html.append("a.arq:hover{text-decoration:underline;}");
    html.append(".tam{color:#8a9b3a;font-size:13px;font-family:Consolas,monospace;}");
    html.append("</style></head><body><div class=\"card\">");
    html.append("<h1>E.D.E.N. P2P &mdash; Compartilhamento na Rede</h1>");
    html.append("<p>Baixe o projeto completo pronto para compilar e rodar com <code>java Principal</code>:</p>");
    html.append("<a class=\"btn\" href=\"/eden_p2p.zip\">&#11015; Baixar Projeto Completo (eden_p2p.zip)</a>");
    html.append("<h3>Arquivos Individuais (" + arquivos.size() + ")</h3><ul>");

    for (Path rel : arquivos) {
      String unix = rel.toString().replace('\\', '/');
      String url = "/" + URLEncoder.encode(unix, "UTF-8").replace("%2F", "/").replace("+", "%20");
      long tam = Files.size(RAIZ.resolve(rel));
      html.append("<li><a class=\"arq\" href=\"").append(url).append("\">").append(unix)
          .append("</a><span class=\"tam\">").append(String.format("%.1f KB", tam / 1024.0))
          .append("</span></li>");
    }

    html.append("</ul></div></body></html>");
    byte[] bytes = html.toString().getBytes(StandardCharsets.UTF_8);
    ex.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
    ex.sendResponseHeaders(200, bytes.length);
    try (OutputStream os = ex.getResponseBody()) {
      os.write(bytes);
    }
  }

  private static byte[] gerarZipProjeto() throws IOException {
    ByteArrayOutputStream baos = new ByteArrayOutputStream();
    try (ZipOutputStream zos = new ZipOutputStream(baos)) {
      for (Path rel : listarArquivosCompartilhaveis()) {
        String entryName = rel.toString().replace('\\', '/');
        zos.putNextEntry(new ZipEntry(entryName));
        zos.write(Files.readAllBytes(RAIZ.resolve(rel)));
        zos.closeEntry();
      }
    }
    return baos.toByteArray();
  }

  private static List<Path> listarArquivosCompartilhaveis() throws IOException {
    List<Path> lista = new ArrayList<>();
    try (Stream<Path> s = Files.walk(RAIZ)) {
      s.filter(Files::isRegularFile).forEach(p -> {
        Path rel = RAIZ.relativize(p);
        if (!deveIgnorar(rel)) {
          lista.add(rel);
        }
      });
    }
    Collections.sort(lista);
    return lista;
  }

  private static boolean deveIgnorar(Path rel) {
    String s = rel.toString().replace('\\', '/');
    if (s.startsWith(".git/") || s.startsWith(".vscode/") || s.startsWith(".markdown-collab/")) {
      return true;
    }
    if (s.endsWith(".class") || s.equals("CompartilharArquivos.java")) {
      return true;
    }
    return false;
  }

  private static List<String> listarIpsLocais() {
    List<String> ips = new ArrayList<>();
    try {
      Enumeration<NetworkInterface> ifaces = NetworkInterface.getNetworkInterfaces();
      while (ifaces != null && ifaces.hasMoreElements()) {
        NetworkInterface ni = ifaces.nextElement();
        if (ni.isLoopback() || !ni.isUp() || ni.isVirtual()) continue;
        String nome = ni.getName() != null ? ni.getName().toLowerCase() : "";
        if (nome.startsWith("docker") || nome.startsWith("veth") || nome.startsWith("vbox") || nome.startsWith("vmnet")) {
          continue;
        }
        Enumeration<InetAddress> addrs = ni.getInetAddresses();
        while (addrs.hasMoreElements()) {
          InetAddress a = addrs.nextElement();
          if (a instanceof Inet4Address && !a.isLoopbackAddress() && !a.isLinkLocalAddress()) {
            ips.add(a.getHostAddress());
          }
        }
      }
    } catch (Exception ignored) {
    }
    return ips;
  }
}
