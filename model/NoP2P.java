/*****************************************************************
* Autor..............: Iury Ramos Sodre
* Matricula..........: 202310440
* Disciplina.........: Sistemas Distribuidos (UESB)
* Nome...............: NoP2P
* Funcao.............: Nucleo Peer-to-Peer puro do E.D.E.N.:
*                      - Discovery UDP automatico na LAN/localhost
*                      - Bootstrap TCP com validacao de nome unico e Deep Snapshot
*                      - Propagacao TCP 1-salto (sem loops) com ACK sincrono
*                      - Chat direto UDP (grupos, privado, VU) com ticks CONFIRM
*                      - Deteccao automatica de queda e propagacao de remocao
*****************************************************************/

package model;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import protocol.MensagemP2P;
import protocol.TipoMensagem;
import utils.LogP2P;

/**
 * Representa um peer autonomo completo da rede E.D.E.N. P2P.
 * Atua simultaneamente como servidor e cliente na mesma porta (TCP + UDP),
 * sem servidor central e sem no lider.
 */
public class NoP2P {

  public static final int PORTA_BASE_PEER = 5001;
  public static final int PORTA_DISCOVERY_BASE = 9876;
  private static final int FAIXA_DISCOVERY = 20; // 9876..9895
  private static final int BUFFER_UDP = 8192;
  private static final int TIMEOUT_CONNECT_MS = 1500;
  private static final int TIMEOUT_CONFIRM_UDP_MS = 1200;

  private final MembroInfo eu;
  private final EstruturaControle estrutura = new EstruturaControle();
  private volatile PeerListener listener;

  private ServerSocket serverSocketTCP;
  private DatagramSocket socketUDP;
  private DatagramSocket socketDiscoveryDedicado;
  private DatagramSocket socketDiscoveryBase;
  private volatile boolean executando = false;
  private final AtomicBoolean encerrado = new AtomicBoolean(false);

  // Rastreio local de ticks das mensagens enviadas por este peer
  private static class RastreioLocal {
    final Set<String> esperados;
    final Set<String> entregues = new HashSet<>();
    final Set<String> lidos = new HashSet<>();
    boolean entregueNotificado = false;
    boolean lidoNotificado = false;

    RastreioLocal(Set<String> esperados) {
      this.esperados = new HashSet<>(esperados);
    }
  }

  private final Map<String, RastreioLocal> rastreios = new ConcurrentHashMap<>();
  private final Map<String, MembroInfo> confirmsPendentes = new ConcurrentHashMap<>();
  private final ScheduledExecutorService agendador = Executors.newScheduledThreadPool(2, r -> {
    Thread t = new Thread(r, "Thread-VerificadorConfirm-P2P");
    t.setDaemon(true);
    return t;
  });

  public NoP2P(String meuNome, String meuIp, int minhaPorta) {
    this.eu = new MembroInfo(meuNome, meuIp, minhaPorta);
  }

  public MembroInfo getEu() {
    return eu;
  }

  public EstruturaControle getEstrutura() {
    return estrutura;
  }

  public void setListener(PeerListener listener) {
    this.listener = listener;
  }

  // =========================================================================
  // UTILITARIOS ESTATICOS: PORTA LIVRE, IP LOCAL E DISCOVERY UDP P2P
  // =========================================================================

  /**
   * Aloca a primeira porta livre a partir de {@code portaBase} disponivel em TCP e UDP.
   *
   * @param portaBase Porta inicial sugerida para a busca.
   * @return Numero da porta livre alocada.
   */
  public static int alocarPortaLivre(int portaBase) {
    for (int p = portaBase; p < portaBase + 500; p++) {
      if (isPortaTcpUdpLivre(p)) {
        return p;
      }
    }
    try (ServerSocket ss = new ServerSocket(0)) {
      return ss.getLocalPort();
    } catch (Exception e) {
      return portaBase;
    }
  }

  private static boolean isPortaTcpUdpLivre(int porta) {
    try (ServerSocket ss = new ServerSocket()) {
      ss.setReuseAddress(false);
      ss.bind(new InetSocketAddress(porta));
      try (DatagramSocket ds = new DatagramSocket(null)) {
        ds.setReuseAddress(false);
        ds.bind(new InetSocketAddress(porta));
        return true;
      }
    } catch (Exception e) {
      return false;
    }
  }

  /**
   * Retorna o IP IPv4 real da interface fisica ativa (Wi-Fi / Ethernet),
   * ignorando adaptadores virtuais (Docker, WSL, Hyper-V, VirtualBox, VMware, VPN)
   * sempre que houver uma interface fisica disponivel. Fallback: 127.0.0.1.
   *
   * @return Endereco IPv4 local da rede LAN ou {@code 127.0.0.1} como fallback.
   */
  public static String obterIpLocalLAN() {
    String melhorIp = null;
    int melhorPontos = -1;
    try {
      Enumeration<NetworkInterface> ifaces = NetworkInterface.getNetworkInterfaces();
      while (ifaces != null && ifaces.hasMoreElements()) {
        NetworkInterface ni = ifaces.nextElement();
        if (ni.isLoopback() || !ni.isUp() || ni.isVirtual()) continue;
        String nome = (ni.getName() != null ? ni.getName() : "").toLowerCase();
        String desc = (ni.getDisplayName() != null ? ni.getDisplayName() : "").toLowerCase();
        boolean virtual = nome.startsWith("docker") || nome.startsWith("br-") || nome.startsWith("veth")
            || nome.startsWith("virbr") || nome.startsWith("vbox") || nome.startsWith("vmnet")
            || nome.startsWith("tun") || nome.startsWith("tap") || nome.startsWith("wg")
            || desc.contains("virtual") || desc.contains("vmware") || desc.contains("vbox")
            || desc.contains("hyper-v") || desc.contains("vethernet") || desc.contains("wsl")
            || desc.contains("docker") || desc.contains("loopback") || desc.contains("tailscale")
            || desc.contains("zerotier") || desc.contains("radmin") || desc.contains("hamachi")
            || desc.contains("bluetooth");

        for (InterfaceAddress ia : ni.getInterfaceAddresses()) {
          InetAddress a = ia.getAddress();
          if (!(a instanceof Inet4Address) || a.isLoopbackAddress() || a.isLinkLocalAddress()) continue;

          int pontos = virtual ? 1 : 20;
          if (ia.getBroadcast() != null) pontos += 5;
          if (a.isSiteLocalAddress()) pontos += 6;
          if (desc.contains("wi-fi") || desc.contains("wifi") || desc.contains("wireless")
              || desc.contains("ethernet") || nome.startsWith("wl") || nome.startsWith("eth") || nome.startsWith("en")) {
            pontos += 10;
          }

          if (pontos > melhorPontos) {
            melhorPontos = pontos;
            melhorIp = a.getHostAddress();
          }
        }
      }
    } catch (Exception ignored) {
    }
    return (melhorIp != null) ? melhorIp : "127.0.0.1";
  }

  private static List<InetAddress> coletarBroadcasts() {
    Set<InetAddress> set = new LinkedHashSet<>();
    try { set.add(InetAddress.getByName("127.0.0.1")); } catch (Exception ignored) {}
    try {
      Enumeration<NetworkInterface> ifaces = NetworkInterface.getNetworkInterfaces();
      while (ifaces != null && ifaces.hasMoreElements()) {
        NetworkInterface ni = ifaces.nextElement();
        if (ni.isLoopback() || !ni.isUp()) continue;
        for (InterfaceAddress ia : ni.getInterfaceAddresses()) {
          if (ia.getBroadcast() != null) {
            set.add(ia.getBroadcast());
          }
        }
      }
    } catch (Exception ignored) {}
    try { set.add(InetAddress.getByName("255.255.255.255")); } catch (Exception ignored) {}
    return new ArrayList<>(set);
  }

  /**
   * Sonda automaticamente via UDP broadcast e loopback todos os peers P2P vivos na rede.
   *
   * @param timeoutMs Janela de escuta em milissegundos (ex: 900ms).
   * @return Lista deduplicada de peers encontrados.
   */
  public static List<MembroInfo> descobrirPeersNaRede(int timeoutMs) {
    Map<String, MembroInfo> encontrados = new LinkedHashMap<>();
    int janela = Math.max(400, timeoutMs);

    try (DatagramSocket ds = new DatagramSocket()) {
      ds.setBroadcast(true);
      ds.setSoTimeout(250);

      byte[] probe = "DISCOVER_EDEN_P2P".getBytes(StandardCharsets.UTF_8);
      List<InetAddress> destinos = coletarBroadcasts();

      for (InetAddress dest : destinos) {
        for (int p = PORTA_DISCOVERY_BASE; p < PORTA_DISCOVERY_BASE + FAIXA_DISCOVERY; p++) {
          try {
            ds.send(new DatagramPacket(probe, probe.length, dest, p));
          } catch (Exception ignored) {
          }
        }
      }

      long limite = System.currentTimeMillis() + janela;
      byte[] buf = new byte[512];
      while (System.currentTimeMillis() < limite) {
        try {
          DatagramPacket resp = new DatagramPacket(buf, buf.length);
          ds.receive(resp);
          String txt = new String(resp.getData(), 0, resp.getLength(), StandardCharsets.UTF_8).trim();
          // Formato: EDEN_P2P_PEER:<nome>:<ip>:<porta>
          if (txt.startsWith("EDEN_P2P_PEER:")) {
            String[] partes = txt.split(":", 4);
            if (partes.length == 4) {
              String nome = partes[1].trim();
              String ip = partes[2].trim();
              int porta = Integer.parseInt(partes[3].trim());
              if ("127.0.0.1".equals(ip) && !resp.getAddress().isLoopbackAddress()) {
                ip = resp.getAddress().getHostAddress();
              }
              String chave = MembroInfo.normalizar(nome);
              encontrados.putIfAbsent(chave, new MembroInfo(nome, ip, porta));
            }
          }
        } catch (SocketTimeoutException ste) {
          if (!encontrados.isEmpty()) break;
        } catch (Exception ignored) {
        }
      }
    } catch (Exception ignored) {
    }

    List<MembroInfo> lista = new ArrayList<>(encontrados.values());
    if (lista.isEmpty()) {
      LogP2P.discovery("Sondagem UDP concluida (" + janela + "ms): nenhum peer ativo encontrado na rede.");
    } else {
      LogP2P.discovery("Sondagem UDP concluida (" + janela + "ms): " + lista.size() + " peer(s) encontrado(s) -> " + lista);
    }
    return lista;
  }

  private String resumoEstrutura() {
    return String.format("peers=%d | grupos=%d | CRC32=0x%08X",
        estrutura.contarPeers(), estrutura.contarGrupos(), estrutura.calcularHashCRC32());
  }

  private static String idCurto(String id) {
    if (id == null) return "--------";
    return id.length() >= 8 ? id.substring(0, 8) : id;
  }

  // =========================================================================
  // CICLO DE VIDA: INICIAR LISTENERS + BOOTSTRAP P2P
  // =========================================================================

  /**
   * Inicia os canais TCP, UDP e Discovery deste peer. Se {@code ipBootstrap} for informado,
   * executa o bootstrap (validacao de nome unico + snapshot + anuncio PEER_ENTROU); caso contrario,
   * inicia uma nova rede P2P com este peer como primeiro membro.
   *
   * @param ipBootstrap Endereco IP de um peer ja conectado, ou {@code null}/vazio para iniciar nova rede.
   * @param portaBootstrap Porta TCP do peer de bootstrap, ou {@code <= 0} para iniciar nova rede.
   * @return {@code null} em caso de sucesso, ou mensagem de erro caso a entrada seja recusada/falhe.
   */
  public String iniciar(String ipBootstrap, int portaBootstrap) {
    try {
      this.executando = true;
      LogP2P.definirPeer(eu.getNome(), eu.getPorta());
      LogP2P.separador("INICIANDO PEER E.D.E.N. P2P  |  " + eu.getNome() + " (" + eu.getIp() + ":" + eu.getPorta() + ")");
      iniciarListenerTCP();
      iniciarListenerUDP();

      if (ipBootstrap == null || ipBootstrap.trim().isEmpty() || portaBootstrap <= 0) {
        estrutura.registrarPeer(eu);
        LogP2P.bootstrap("Nenhum peer de bootstrap informado -> iniciando nova rede P2P como 1o peer.");
        LogP2P.estrutura("Estado inicial: " + resumoEstrutura());
      } else {
        LogP2P.bootstrap("Conectando ao peer de bootstrap " + ipBootstrap.trim() + ":" + portaBootstrap + " via TCP...");
        String erroBootstrap = realizarBootstrap(ipBootstrap.trim(), portaBootstrap);
        if (erroBootstrap != null) {
          LogP2P.erro("Bootstrap recusado/falhou: " + erroBootstrap);
          encerrar(false);
          return erroBootstrap;
        }
        LogP2P.bootstrap("Entrada na rede P2P concluida com sucesso! " + resumoEstrutura());
      }

      iniciarFarolDiscovery();
      notificarEstruturaAtualizada();
      return null;
    } catch (Exception e) {
      LogP2P.erro("Falha ao inicializar sockets na porta " + eu.getPorta() + ": " + e.getMessage());
      encerrar(false);
      return "Falha ao abrir porta " + eu.getPorta() + ": " + e.getMessage();
    }
  }

  private String realizarBootstrap(String ipBootstrap, int portaBootstrap) {
    long t0 = System.currentTimeMillis();
    try (Socket s = new Socket()) {
      s.setTcpNoDelay(true);
      s.connect(new InetSocketAddress(ipBootstrap, portaBootstrap), 3000);
      s.setSoTimeout(5000);

      if (!"127.0.0.1".equals(ipBootstrap) && !"localhost".equalsIgnoreCase(ipBootstrap)) {
        String ipSaida = s.getLocalAddress().getHostAddress();
        if (ipSaida != null && !ipSaida.isEmpty() && !"0.0.0.0".equals(ipSaida)) {
          eu.setIp(ipSaida);
        }
      }

      ObjectOutputStream oos = new ObjectOutputStream(s.getOutputStream());
      oos.flush();
      ObjectInputStream ois = new ObjectInputStream(s.getInputStream());

      LogP2P.tcpTx("SOLICITAR_ENTRADA (" + eu + ") -> " + ipBootstrap + ":" + portaBootstrap);
      oos.writeUnshared(MensagemP2P.solicitarEntrada(eu));
      oos.flush();

      Object respObj = ois.readObject();
      if (!(respObj instanceof MensagemP2P)) {
        return "Resposta invalida do peer de bootstrap.";
      }
      MensagemP2P resp = (MensagemP2P) respObj;
      if (resp.getTipo() != TipoMensagem.SNAPSHOT_RESPOSTA) {
        return "Protocolo inesperado no bootstrap: " + resp.getTipo();
      }
      if (!resp.isAceito()) {
        LogP2P.tcpRx("SNAPSHOT_RESPOSTA [RECUSADO] de " + resp.getRemetente() + " -> " + resp.getTexto());
        return (resp.getTexto() != null && !resp.getTexto().isEmpty())
            ? resp.getTexto()
            : "Entrada recusada pela rede P2P.";
      }

      if (resp.getSnapshot() != null) {
        // Defesa em profundidade: se o peer de bootstrap ainda tinha 127.0.0.1 no snapshot,
        // corrige para o IP real usado na conexao TCP para nunca enviar pacotes para localhost errado.
        if (!"127.0.0.1".equals(ipBootstrap) && !"localhost".equalsIgnoreCase(ipBootstrap)
            && resp.getRemetente() != null) {
          MembroInfo infoBoot = resp.getSnapshot().buscarPeer(resp.getRemetente());
          if (infoBoot != null && ("127.0.0.1".equals(infoBoot.getIp()) || "0.0.0.0".equals(infoBoot.getIp()))) {
            infoBoot.setIp(ipBootstrap);
            resp.getSnapshot().registrarPeer(infoBoot);
            for (String g : resp.getSnapshot().listarGruposDoUsuario(infoBoot.getNome())) {
              resp.getSnapshot().entrarGrupo(g, infoBoot);
            }
          }
        }
        estrutura.instalarSnapshot(resp.getSnapshot());
      }
      estrutura.registrarPeer(eu);
      long dt = System.currentTimeMillis() - t0;
      LogP2P.tcpRx("SNAPSHOT_RESPOSTA [ACEITO] de '" + resp.getRemetente() + "' em " + dt + "ms -> " + resumoEstrutura());

      // Anuncia PEER_ENTROU diretamente aos demais peers conhecidos (exceto bootstrap e eu mesmo)
      int demais = Math.max(0, estrutura.contarPeers() - 2);
      if (demais > 0) {
        LogP2P.bootstrap("Anunciando PEER_ENTROU diretamente para os outros " + demais + " peer(s) da rede...");
      }
      propagarControleExcluindo(MensagemP2P.peerEntrou(eu), resp.getRemetente());
      return null;
    } catch (Exception e) {
      return "Nao foi possivel conectar ao peer " + ipBootstrap + ":" + portaBootstrap + " (" + e.getMessage() + ")";
    }
  }

  public void encerrar(boolean avisarRede) {
    if (!encerrado.compareAndSet(false, true)) {
      return;
    }
    this.executando = false;
    if (avisarRede) {
      LogP2P.sistema("Saida graciosa solicitada: removendo-se da estrutura local e propagando PEER_SAIU...");
      estrutura.removerPeer(eu.getNome());
      propagarControle(MensagemP2P.peerSaiu(eu.getNome(), "SAIDA"));
    }
    agendador.shutdownNow();
    fecharSilencioso(serverSocketTCP);
    fecharSilencioso(socketUDP);
    fecharSilencioso(socketDiscoveryDedicado);
    fecharSilencioso(socketDiscoveryBase);
    LogP2P.sistema("Peer '" + eu.getNome() + "' encerrado. Sockets TCP/UDP/Discovery liberados.");
  }

  private static void fecharSilencioso(AutoCloseable c) {
    if (c != null) {
      try { c.close(); } catch (Exception ignored) {}
    }
  }

  // =========================================================================
  // OPERACOES DE CONTROLE (APLICADAS LOCALMENTE + PROPAGACAO 1-SALTO TCP)
  // =========================================================================

  public boolean criarOuEntrarGrupo(String nomeGrupo) {
    if (nomeGrupo == null || nomeGrupo.trim().isEmpty()) return false;
    String g = nomeGrupo.trim();
    boolean jaExistia = estrutura.listarNomesGrupos().stream().anyMatch(x -> x.equalsIgnoreCase(g));
    boolean entrou = estrutura.entrarGrupo(g, eu);
    LogP2P.estrutura((!jaExistia ? "CRIAR_GRUPO" : "ENTRAR_GRUPO") + " '" + g + "' aplicado localmente -> " + resumoEstrutura());
    if (!jaExistia) {
      propagarControle(MensagemP2P.criarGrupo(g, eu));
    } else {
      propagarControle(MensagemP2P.entrarGrupo(g, eu));
    }
    notificarEstruturaAtualizada();
    return entrou;
  }

  public boolean sairGrupo(String nomeGrupo) {
    if (nomeGrupo == null || nomeGrupo.trim().isEmpty()) return false;
    String g = nomeGrupo.trim();
    boolean saiu = estrutura.sairGrupo(g, eu.getNome());
    if (saiu) {
      LogP2P.estrutura("SAIR_GRUPO '" + g + "' aplicado localmente -> " + resumoEstrutura());
      propagarControle(MensagemP2P.sairGrupo(g, eu.getNome()));
      notificarEstruturaAtualizada();
    }
    return saiu;
  }

  public void bloquear(String alvo) {
    if (alvo == null || alvo.trim().isEmpty()) return;
    estrutura.bloquear(eu.getNome(), alvo.trim());
    LogP2P.estrutura("BLOQUEAR '" + alvo.trim() + "' aplicado localmente -> " + resumoEstrutura());
    propagarControle(MensagemP2P.bloquear(eu.getNome(), alvo.trim()));
    notificarEstruturaAtualizada();
  }

  public void desbloquear(String alvo) {
    if (alvo == null || alvo.trim().isEmpty()) return;
    estrutura.desbloquear(eu.getNome(), alvo.trim());
    LogP2P.estrutura("DESBLOQUEAR '" + alvo.trim() + "' aplicado localmente -> " + resumoEstrutura());
    propagarControle(MensagemP2P.desbloquear(eu.getNome(), alvo.trim()));
    notificarEstruturaAtualizada();
  }

  // =========================================================================
  // OPERACOES DE CHAT DIRETO VIA UDP + TICKS CONFIRM + DETECCAO DE QUEDA
  // =========================================================================

  /**
   * Envia mensagem para todos os membros de um grupo diretamente via UDP (sem intermediarios).
   *
   * @param nomeGrupo Nome do grupo destinatario.
   * @param texto Conteudo textual da mensagem.
   * @param isVU {@code true} se a mensagem for de visualizacao unica (VU).
   * @return UUID da mensagem enviada.
   */
  public String enviarMensagemGrupo(String nomeGrupo, String texto, boolean isVU) {
    MensagemP2P msg = MensagemP2P.chatGrupo(nomeGrupo, eu, texto, isVU);
    List<MembroInfo> membros = estrutura.listarMembrosGrupo(nomeGrupo);

    Set<String> esperados = new HashSet<>();
    for (MembroInfo m : membros) {
      if (MembroInfo.normalizar(m.getNome()).equals(MembroInfo.normalizar(eu.getNome()))) continue;
      if (estrutura.isBloqueadoMutuo(eu.getNome(), m.getNome())) continue;
      esperados.add(MembroInfo.normalizar(m.getNome()));
    }
    rastreios.put(msg.getIdMensagem(), new RastreioLocal(esperados));

    int enviados = 0;
    for (MembroInfo m : membros) {
      if (MembroInfo.normalizar(m.getNome()).equals(MembroInfo.normalizar(eu.getNome()))) continue;
      if (estrutura.isBloqueadoMutuo(eu.getNome(), m.getNome())) {
        LogP2P.aviso("Envio em grupo '" + nomeGrupo + "' ignorado para '" + m.getNome() + "' (bloqueio mutuo).");
        continue;
      }
      int bytes = enviarUdpUnico(m, msg);
      LogP2P.udpTx("CHAT_GRUPO" + (isVU ? " [VU]" : "") + " [" + idCurto(msg.getIdMensagem())
          + "] grupo='" + nomeGrupo + "' -> " + m + " (" + bytes + " bytes)");
      agendarVerificacaoConfirm(msg.getIdMensagem(), m);
      enviados++;
    }
    if (enviados == 0) {
      LogP2P.udpTx("CHAT_GRUPO [" + idCurto(msg.getIdMensagem()) + "] grupo='" + nomeGrupo + "' (nenhum outro membro no grupo).");
    }

    // Status 1: disparada na rede P2P
    notificarTick(msg.getIdMensagem(), 1, eu.getNome());
    return msg.getIdMensagem();
  }

  /**
   * Envia mensagem privada diretamente via UDP para o peer destinatario.
   *
   * @param nomeDestino Nome do peer destinatario.
   * @param texto Conteudo textual da mensagem.
   * @param isVU {@code true} se a mensagem for de visualizacao unica (VU).
   * @return UUID da mensagem enviada.
   */
  public String enviarMensagemPrivada(String nomeDestino, String texto, boolean isVU) {
    MensagemP2P msg = MensagemP2P.chatPrivado(nomeDestino, eu, texto, isVU);
    MembroInfo dest = estrutura.buscarPeer(nomeDestino);
    if (dest == null || estrutura.isBloqueadoMutuo(eu.getNome(), nomeDestino)) {
      LogP2P.aviso("CHAT_PRIVADO [" + idCurto(msg.getIdMensagem()) + "] para '" + nomeDestino
          + "' nao enviado (" + (dest == null ? "peer offline/desconhecido" : "bloqueio mutuo") + ").");
      notificarTick(msg.getIdMensagem(), -1, nomeDestino);
      return msg.getIdMensagem();
    }

    rastreios.put(msg.getIdMensagem(), new RastreioLocal(Collections.singleton(MembroInfo.normalizar(dest.getNome()))));
    int bytes = enviarUdpUnico(dest, msg);
    LogP2P.udpTx("CHAT_PRIVADO" + (isVU ? " [VU]" : "") + " [" + idCurto(msg.getIdMensagem())
        + "] -> " + dest + " (" + bytes + " bytes)");
    agendarVerificacaoConfirm(msg.getIdMensagem(), dest);

    notificarTick(msg.getIdMensagem(), 1, eu.getNome());
    return msg.getIdMensagem();
  }

  /**
   * Envia recibo CONFIRM (Status 3 = Lido) diretamente via UDP ao autor original da mensagem.
   *
   * @param idMensagem UUID da mensagem lida.
   * @param nomeAutor Nome do peer autor original da mensagem.
   * @param escopo Escopo da conversa (nome do grupo ou do destinatario privado).
   */
  public void enviarConfirmLeitura(String idMensagem, String nomeAutor, String escopo) {
    if (idMensagem == null || nomeAutor == null) return;
    MembroInfo autor = estrutura.buscarPeer(nomeAutor);
    if (autor != null) {
      enviarUdpUnico(autor, MensagemP2P.confirm(idMensagem, 3, eu.getNome(), escopo));
      LogP2P.confirm("Enviado CONFIRM Status=3 (LIDO) [" + idCurto(idMensagem) + "] -> " + autor + " (" + escopo + ")");
    }
  }

  // =========================================================================
  // PROPAGACAO TCP 1-SALTO E DETECCAO DE QUEDA
  // =========================================================================

  private void propagarControle(MensagemP2P msg) {
    propagarControleExcluindo(msg, null);
  }

  private void propagarControleExcluindo(MensagemP2P msg, String nomeIgnorado) {
    List<MembroInfo> alvos = estrutura.listarPeers();
    List<String> caidos = new ArrayList<>();

    for (MembroInfo alvo : alvos) {
      if (MembroInfo.normalizar(alvo.getNome()).equals(MembroInfo.normalizar(eu.getNome()))) continue;
      if (nomeIgnorado != null && MembroInfo.normalizar(alvo.getNome()).equals(MembroInfo.normalizar(nomeIgnorado))) continue;
      if (!enviarTcpUnico(alvo, msg)) {
        caidos.add(alvo.getNome());
      }
    }

    if (!caidos.isEmpty() && msg.getTipo() != TipoMensagem.PEER_SAIU) {
      for (String nomeCaido : caidos) {
        tratarPeerCaido(nomeCaido);
      }
    }
  }

  private boolean enviarTcpUnico(MembroInfo destino, MensagemP2P msg) {
    long t0 = System.currentTimeMillis();
    String detalhe = (msg.getNomeGrupo() != null) ? (" grupo='" + msg.getNomeGrupo() + "'")
        : (msg.getDestinatario() != null ? (" alvo='" + msg.getDestinatario() + "'") : "");
    try (Socket s = new Socket()) {
      s.setTcpNoDelay(true);
      s.connect(new InetSocketAddress(destino.getIp(), destino.getPorta()), TIMEOUT_CONNECT_MS);
      s.setSoTimeout(2500);
      ObjectOutputStream oos = new ObjectOutputStream(s.getOutputStream());
      oos.flush();
      ObjectInputStream ois = new ObjectInputStream(s.getInputStream());
      oos.writeUnshared(msg);
      oos.flush();
      boolean ok = ois.readBoolean();
      long dt = System.currentTimeMillis() - t0;
      LogP2P.tcpTx(msg.getTipo() + detalhe + " -> " + destino + " | ACK=" + (ok ? "OK" : "FAIL") + " (" + dt + "ms)");
      return ok;
    } catch (Exception e) {
      long dt = System.currentTimeMillis() - t0;
      LogP2P.queda("Falha TCP ao enviar " + msg.getTipo() + " -> " + destino + " (" + dt + "ms): " + e.getMessage());
      return false;
    }
  }

  private boolean testarLivenessTcp(MembroInfo destino) {
    try (Socket s = new Socket()) {
      s.setTcpNoDelay(true);
      s.connect(new InetSocketAddress(destino.getIp(), destino.getPorta()), 1000);
      s.setSoTimeout(1200);
      ObjectOutputStream oos = new ObjectOutputStream(s.getOutputStream());
      oos.flush();
      ObjectInputStream ois = new ObjectInputStream(s.getInputStream());
      oos.writeUnshared(MensagemP2P.ping(eu.getNome()));
      oos.flush();
      Object resp = ois.readObject();
      return (resp instanceof MensagemP2P && ((MensagemP2P) resp).getTipo() == TipoMensagem.PONG);
    } catch (Exception e) {
      return false;
    }
  }

  private void tratarPeerCaido(String nomeCaido) {
    if (nomeCaido == null || MembroInfo.normalizar(nomeCaido).equals(MembroInfo.normalizar(eu.getNome()))) return;
    if (estrutura.removerPeer(nomeCaido)) {
      LogP2P.queda("Peer '" + nomeCaido + "' confirmado INACESSIVEL! Removido localmente -> " + resumoEstrutura());
      LogP2P.queda("Propagando PEER_SAIU(QUEDA) de '" + nomeCaido + "' para todos os peers vivos restantes...");
      propagarControle(MensagemP2P.peerSaiu(nomeCaido, "QUEDA"));
      notificarEstruturaAtualizada();
    }
  }

  private int enviarUdpUnico(MembroInfo destino, MensagemP2P msg) {
    try (DatagramSocket ds = new DatagramSocket()) {
      ByteArrayOutputStream baos = new ByteArrayOutputStream();
      ObjectOutputStream oos = new ObjectOutputStream(baos);
      oos.writeUnshared(msg);
      oos.flush();
      byte[] dados = baos.toByteArray();
      ds.send(new DatagramPacket(dados, dados.length, InetAddress.getByName(destino.getIp()), destino.getPorta()));
      return dados.length;
    } catch (Exception e) {
      LogP2P.erro("Falha ao enviar datagrama UDP " + msg.getTipo() + " para " + destino + ": " + e.getMessage());
      return 0;
    }
  }

  private void agendarVerificacaoConfirm(String idMsg, MembroInfo dest) {
    final String chave = idMsg + ":" + MembroInfo.normalizar(dest.getNome());
    confirmsPendentes.put(chave, dest);
    agendador.schedule(() -> {
      MembroInfo pend = confirmsPendentes.remove(chave);
      if (pend != null && executando) {
        LogP2P.aviso("Sem CONFIRM UDP de '" + pend.getNome() + "' [" + idCurto(idMsg)
            + "] apos " + TIMEOUT_CONFIRM_UDP_MS + "ms. Sondando via TCP PING...");
        if (!testarLivenessTcp(pend)) {
          tratarPeerCaido(pend.getNome());
        } else {
          LogP2P.aviso("Peer '" + pend.getNome() + "' respondeu PONG (vivo; apenas perda momentanea de pacote UDP).");
        }
      }
    }, TIMEOUT_CONFIRM_UDP_MS, TimeUnit.MILLISECONDS);
  }

  // =========================================================================
  // LISTENERS (TCP CONTROLE + UDP CHAT + FAROL DISCOVERY)
  // =========================================================================

  private void iniciarListenerTCP() throws IOException {
    serverSocketTCP = new ServerSocket();
    serverSocketTCP.setReuseAddress(true);
    serverSocketTCP.bind(new InetSocketAddress(eu.getPorta()));
    LogP2P.sistema("Listener TCP (controle/snapshot) escutando em 0.0.0.0:" + eu.getPorta());

    Thread t = new Thread(() -> {
      while (executando && !serverSocketTCP.isClosed()) {
        try {
          Socket cliente = serverSocketTCP.accept();
          cliente.setTcpNoDelay(true);
          Thread w = new Thread(() -> atenderConexaoTCP(cliente), "Thread-P2P-TCP-Worker");
          w.setDaemon(true);
          w.start();
        } catch (Exception e) {
          if (!executando) break;
        }
      }
    }, "Thread-P2P-ListenerTCP-" + eu.getPorta());
    t.setDaemon(true);
    t.start();
  }

  private void atenderConexaoTCP(Socket s) {
    try (Socket sock = s) {
      sock.setSoTimeout(4000);
      ObjectOutputStream oos = new ObjectOutputStream(sock.getOutputStream());
      oos.flush();
      ObjectInputStream ois = new ObjectInputStream(sock.getInputStream());

      Object obj = ois.readObject();
      if (!(obj instanceof MensagemP2P)) return;
      MensagemP2P msg = (MensagemP2P) obj;

      if (msg.getMembro() != null && sock.getInetAddress() != null && !sock.getInetAddress().isLoopbackAddress()) {
        if ("127.0.0.1".equals(msg.getMembro().getIp()) || "0.0.0.0".equals(msg.getMembro().getIp())) {
          msg.getMembro().setIp(sock.getInetAddress().getHostAddress());
        }
      }

      switch (msg.getTipo()) {
        case SOLICITAR_ENTRADA:
          tratarSolicitacaoEntrada(msg, oos);
          break;

        case PING:
          oos.writeUnshared(MensagemP2P.pong(eu.getNome()));
          oos.flush();
          break;

        case PEER_ENTROU:
          if (msg.getMembro() != null) {
            boolean novo = estrutura.registrarPeer(msg.getMembro());
            LogP2P.tcpRx("PEER_ENTROU de " + msg.getMembro() + (novo ? " [NOVO]" : " [IDEMPOTENTE]") + " -> " + resumoEstrutura());
            if (novo) {
              notificarEstruturaAtualizada();
            }
          }
          oos.writeBoolean(true);
          oos.flush();
          break;

        case CRIAR_GRUPO:
          if (msg.getNomeGrupo() != null && msg.getMembro() != null) {
            estrutura.criarGrupo(msg.getNomeGrupo(), msg.getMembro());
            LogP2P.tcpRx("CRIAR_GRUPO '" + msg.getNomeGrupo() + "' por '" + msg.getMembro().getNome()
                + "' (aplicado, sem retransmitir) -> " + resumoEstrutura());
            notificarEstruturaAtualizada();
          }
          oos.writeBoolean(true);
          oos.flush();
          break;

        case ENTRAR_GRUPO:
          if (msg.getNomeGrupo() != null && msg.getMembro() != null) {
            boolean novo = estrutura.entrarGrupo(msg.getNomeGrupo(), msg.getMembro());
            LogP2P.tcpRx("ENTRAR_GRUPO '" + msg.getNomeGrupo() + "' por '" + msg.getMembro().getNome()
                + "'" + (novo ? "" : " [IDEMPOTENTE]") + " -> " + resumoEstrutura());
            if (novo && estrutura.isMembro(msg.getNomeGrupo(), eu.getNome())) {
              notificarEventoGrupo(msg.getNomeGrupo(), msg.getMembro().getNome() + " entrou no grupo.");
            }
            notificarEstruturaAtualizada();
          }
          oos.writeBoolean(true);
          oos.flush();
          break;

        case SAIR_GRUPO:
          if (msg.getNomeGrupo() != null && msg.getRemetente() != null) {
            boolean estavaNoGrupo = estrutura.isMembro(msg.getNomeGrupo(), eu.getNome());
            boolean saiu = estrutura.sairGrupo(msg.getNomeGrupo(), msg.getRemetente());
            LogP2P.tcpRx("SAIR_GRUPO '" + msg.getNomeGrupo() + "' por '" + msg.getRemetente()
                + "' -> " + resumoEstrutura());
            if (saiu && estavaNoGrupo) {
              notificarEventoGrupo(msg.getNomeGrupo(), msg.getRemetente() + " saiu do grupo.");
            }
            notificarEstruturaAtualizada();
          }
          oos.writeBoolean(true);
          oos.flush();
          break;

        case BLOQUEAR:
          if (msg.getRemetente() != null && msg.getDestinatario() != null) {
            estrutura.bloquear(msg.getRemetente(), msg.getDestinatario());
            LogP2P.tcpRx("BLOQUEAR '" + msg.getRemetente() + "' -> '" + msg.getDestinatario() + "' | " + resumoEstrutura());
            notificarEstruturaAtualizada();
          }
          oos.writeBoolean(true);
          oos.flush();
          break;

        case DESBLOQUEAR:
          if (msg.getRemetente() != null && msg.getDestinatario() != null) {
            estrutura.desbloquear(msg.getRemetente(), msg.getDestinatario());
            LogP2P.tcpRx("DESBLOQUEAR '" + msg.getRemetente() + "' -> '" + msg.getDestinatario() + "' | " + resumoEstrutura());
            notificarEstruturaAtualizada();
          }
          oos.writeBoolean(true);
          oos.flush();
          break;

        case PEER_SAIU:
          if (msg.getRemetente() != null) {
            boolean rem = estrutura.removerPeer(msg.getRemetente());
            String motivo = (msg.getTexto() != null && !msg.getTexto().isEmpty()) ? msg.getTexto() : "SAIDA";
            LogP2P.tcpRx("PEER_SAIU '" + msg.getRemetente() + "' (motivo=" + motivo + ")"
                + (rem ? " [REMOVIDO]" : " [JA AUSENTE]") + " -> " + resumoEstrutura());
            if (rem) {
              notificarEstruturaAtualizada();
            }
          }
          oos.writeBoolean(true);
          oos.flush();
          break;

        default:
          break;
      }
    } catch (Exception ignored) {
    }
  }

  private void tratarSolicitacaoEntrada(MensagemP2P msg, ObjectOutputStream oos) throws IOException {
    MembroInfo entrante = msg.getMembro();
    if (entrante == null || entrante.getNome().isEmpty()) {
      oos.writeUnshared(MensagemP2P.snapshotResposta(false, eu.getNome(), "Dados de peer invalidos.", null));
      oos.flush();
      return;
    }

    EstruturaControle snap;
    synchronized (estrutura) {
      if (estrutura.existePeer(entrante.getNome())) {
        MembroInfo existente = estrutura.buscarPeer(entrante.getNome());
        if (existente != null
            && !MembroInfo.normalizar(existente.getNome()).equals(MembroInfo.normalizar(eu.getNome()))
            && !testarLivenessTcp(existente)) {
          estrutura.removerPeer(existente.getNome());
        } else {
          LogP2P.aviso("SOLICITAR_ENTRADA recusado para '" + entrante.getNome() + "': nome duplicado na rede.");
          oos.writeUnshared(MensagemP2P.snapshotResposta(false, eu.getNome(),
              "Nome de usuario '" + entrante.getNome() + "' ja esta em uso na rede.", null));
          oos.flush();
          return;
        }
      }
      estrutura.registrarPeer(entrante);
      snap = estrutura.copiarProfundo();
    }

    LogP2P.bootstrap("SOLICITAR_ENTRADA [ACEITO] para " + entrante + " -> enviando Deep SNAPSHOT (" + resumoEstrutura() + ")");
    oos.writeUnshared(MensagemP2P.snapshotResposta(true, eu.getNome(), "OK", snap));
    oos.flush();
    notificarEstruturaAtualizada();
  }

  private void iniciarListenerUDP() throws SocketException {
    socketUDP = new DatagramSocket(null);
    socketUDP.setReuseAddress(true);
    socketUDP.bind(new InetSocketAddress(eu.getPorta()));
    LogP2P.sistema("Listener UDP (chat direto/CONFIRM) escutando em 0.0.0.0:" + eu.getPorta());

    Thread t = new Thread(() -> {
      byte[] buf = new byte[BUFFER_UDP];
      while (executando && !socketUDP.isClosed()) {
        try {
          DatagramPacket pkt = new DatagramPacket(buf, buf.length);
          socketUDP.receive(pkt);

          ByteArrayInputStream bais = new ByteArrayInputStream(pkt.getData(), 0, pkt.getLength());
          ObjectInputStream ois = new ObjectInputStream(bais);
          Object obj = ois.readObject();
          if (!(obj instanceof MensagemP2P)) continue;
          MensagemP2P msg = (MensagemP2P) obj;
          String ipOrig = pkt.getAddress().getHostAddress();

          switch (msg.getTipo()) {
            case CHAT_GRUPO:
              if (msg.getNomeGrupo() != null && estrutura.isMembro(msg.getNomeGrupo(), eu.getNome())) {
                LogP2P.udpRx("CHAT_GRUPO" + (msg.isVisualizacaoUnica() ? " [VU]" : "") + " ["
                    + idCurto(msg.getIdMensagem()) + "] grupo='" + msg.getNomeGrupo() + "' de '"
                    + msg.getRemetente() + "' (" + ipOrig + ") | " + pkt.getLength() + " bytes");
                enviarConfirmEntrega(msg, ipOrig, msg.getNomeGrupo());
                String texto = estrutura.isBloqueadoMutuo(eu.getNome(), msg.getRemetente()) ? "~BLOCKED~" : msg.getTexto();
                MembroInfo rem = (msg.getMembro() != null) ? msg.getMembro() : new MembroInfo(msg.getRemetente(), ipOrig, 0);
                PeerListener l = this.listener;
                if (l != null) {
                  l.onMessageReceived(msg.getIdMensagem(), msg.getNomeGrupo(), rem, texto, false, msg.isVisualizacaoUnica());
                }
              }
              break;

            case CHAT_PRIVADO:
              LogP2P.udpRx("CHAT_PRIVADO" + (msg.isVisualizacaoUnica() ? " [VU]" : "") + " ["
                  + idCurto(msg.getIdMensagem()) + "] de '" + msg.getRemetente()
                  + "' (" + ipOrig + ") | " + pkt.getLength() + " bytes");
              enviarConfirmEntrega(msg, ipOrig, "@" + eu.getNome());
              if (!estrutura.isBloqueadoMutuo(eu.getNome(), msg.getRemetente())) {
                MembroInfo rem = (msg.getMembro() != null) ? msg.getMembro() : new MembroInfo(msg.getRemetente(), ipOrig, 0);
                PeerListener l = this.listener;
                if (l != null) {
                  l.onMessageReceived(msg.getIdMensagem(), "@" + rem.getNome(), rem, msg.getTexto(), true, msg.isVisualizacaoUnica());
                }
              }
              break;

            case CONFIRM:
              processarConfirmRecebido(msg);
              break;

            default:
              break;
          }
        } catch (SocketException se) {
          if (!executando) break;
        } catch (Exception ignored) {
        }
      }
    }, "Thread-P2P-ListenerUDP-" + eu.getPorta());
    t.setDaemon(true);
    t.start();
  }

  private void enviarConfirmEntrega(MensagemP2P msg, String ipOrig, String escopo) {
    if (msg.getIdMensagem() == null || msg.getRemetente() == null) return;
    MembroInfo autor = estrutura.buscarPeer(msg.getRemetente());
    if (autor == null && msg.getMembro() != null) {
      autor = new MembroInfo(msg.getMembro().getNome(), ipOrig, msg.getMembro().getPorta());
    }
    if (autor != null) {
      enviarUdpUnico(autor, MensagemP2P.confirm(msg.getIdMensagem(), 2, eu.getNome(), escopo));
      LogP2P.confirm("Enviado CONFIRM Status=2 (ENTREGUE) [" + idCurto(msg.getIdMensagem()) + "] -> " + autor);
    }
  }

  private void processarConfirmRecebido(MensagemP2P msg) {
    String idMsg = msg.getIdMensagem();
    String confirmador = msg.getRemetente();
    if (idMsg == null || confirmador == null) return;

    String normConf = MembroInfo.normalizar(confirmador);
    confirmsPendentes.remove(idMsg + ":" + normConf);

    RastreioLocal r = rastreios.get(idMsg);
    if (r == null) {
      notificarTick(idMsg, msg.getStatusConfirm(), confirmador);
      return;
    }

    synchronized (r) {
      if (msg.getStatusConfirm() == 2) {
        r.entregues.add(normConf);
        LogP2P.confirm("Recebido CONFIRM Status=2 (ENTREGUE) [" + idCurto(idMsg) + "] de '" + confirmador
            + "' (" + r.entregues.size() + "/" + r.esperados.size() + ")");
        if (!r.entregueNotificado) {
          r.entregueNotificado = true;
          notificarTick(idMsg, 2, confirmador);
        }
      } else if (msg.getStatusConfirm() >= 3) {
        r.entregues.add(normConf);
        r.lidos.add(normConf);
        boolean todos = !r.esperados.isEmpty() && r.lidos.containsAll(r.esperados);
        LogP2P.confirm("Recebido CONFIRM Status=3 (LIDO) [" + idCurto(idMsg) + "] de '" + confirmador
            + "' (" + r.lidos.size() + "/" + r.esperados.size() + (todos ? " - TODOS LERAM!" : "") + ")");
        if (!r.entregueNotificado) {
          r.entregueNotificado = true;
          notificarTick(idMsg, 2, confirmador);
        }
        if (!r.lidoNotificado && todos) {
          r.lidoNotificado = true;
          notificarTick(idMsg, 3, confirmador);
        }
      }
    }
  }

  private void iniciarFarolDiscovery() {
    int portaDedicada = PORTA_DISCOVERY_BASE + Math.floorMod(eu.getPorta() - PORTA_BASE_PEER, FAIXA_DISCOVERY);
    socketDiscoveryDedicado = abrirFarolNaPorta(portaDedicada, "Thread-P2P-Discovery-" + portaDedicada);
    if (portaDedicada != PORTA_DISCOVERY_BASE) {
      socketDiscoveryBase = abrirFarolNaPorta(PORTA_DISCOVERY_BASE, "Thread-P2P-Discovery-Base");
    }
    LogP2P.discovery("Farol UDP P2P ativo na porta " + portaDedicada
        + (socketDiscoveryBase != null ? (" (+ base " + PORTA_DISCOVERY_BASE + ")") : ""));
  }

  private DatagramSocket abrirFarolNaPorta(int porta, String nomeThread) {
    try {
      DatagramSocket ds = new DatagramSocket(null);
      ds.setReuseAddress(true);
      ds.setBroadcast(true);
      ds.bind(new InetSocketAddress(porta));

      Thread t = new Thread(() -> {
        byte[] buf = new byte[256];
        while (executando && !ds.isClosed()) {
          try {
            DatagramPacket pkt = new DatagramPacket(buf, buf.length);
            ds.receive(pkt);
            String txt = new String(pkt.getData(), 0, pkt.getLength(), StandardCharsets.UTF_8).trim();
            if ("DISCOVER_EDEN_P2P".equalsIgnoreCase(txt)) {
              String ipAnuncio = ("127.0.0.1".equals(eu.getIp()) && !pkt.getAddress().isLoopbackAddress())
                  ? obterIpLocalLAN()
                  : eu.getIp();
              String resp = "EDEN_P2P_PEER:" + eu.getNome() + ":" + ipAnuncio + ":" + eu.getPorta();
              byte[] dados = resp.getBytes(StandardCharsets.UTF_8);
              ds.send(new DatagramPacket(dados, dados.length, pkt.getAddress(), pkt.getPort()));
            }
          } catch (Exception e) {
            if (!executando) break;
          }
        }
      }, nomeThread);
      t.setDaemon(true);
      t.start();
      return ds;
    } catch (Exception ignored) {
      return null;
    }
  }

  private void notificarEstruturaAtualizada() {
    PeerListener l = this.listener;
    if (l != null) {
      l.onEstruturaAtualizada();
    }
  }

  private void notificarTick(String idMsg, int status, String confirmador) {
    PeerListener l = this.listener;
    if (l != null) {
      l.onTickReceived(idMsg, status, confirmador);
    }
  }

  private void notificarEventoGrupo(String grupo, String msg) {
    PeerListener l = this.listener;
    if (l != null) {
      l.onEventoGrupo(grupo, msg);
    }
  }
}
