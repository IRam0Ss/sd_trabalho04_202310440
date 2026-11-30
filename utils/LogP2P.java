/*****************************************************************
* Autor..............: Iury Ramos Sodre
* Matricula..........: 202310440
* Disciplina.........: Sistemas Distribuidos (UESB)
* Nome...............: LogP2P
* Funcao.............: Logger estruturado colorido (ANSI) para acompanhamento
*                      e depuracao em tempo real de cada peer P2P.
*****************************************************************/

package utils;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * Formata e separa visualmente todos os eventos do peer no terminal:
 * <pre>
 * [14:50:12.345] [marlos @ :5001] [TCP-TX]    CRIAR_GRUPO 'sd' -&gt; marta (127.0.0.1:5002) | ACK OK (3 ms)
 * </pre>
 * As cores ANSI podem ser desativadas passando {@code -Dcores=false}.
 */
public final class LogP2P {

  private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");
  private static final boolean CORES = !"false".equalsIgnoreCase(System.getProperty("cores"))
      && System.getenv("NO_COLOR") == null;

  private static final String RESET   = "\u001B[0m";
  private static final String NEGRITO = "\u001B[1m";
  private static final String CINZA   = "\u001B[90m";
  private static final String VERMELHO = "\u001B[31m";
  private static final String VERDE   = "\u001B[32m";
  private static final String AMARELO = "\u001B[33m";
  private static final String AZUL    = "\u001B[34m";
  private static final String MAGENTA = "\u001B[35m";
  private static final String CIANO   = "\u001B[36m";
  private static final String BRANCO  = "\u001B[37m";

  private static volatile String identidadePeer = "INICIANDO";

  private LogP2P() {
  }

  /**
   * Define a identidade exibida em todas as linhas de log deste processo.
   *
   * @param nome Nome do peer local.
   * @param porta Porta TCP/UDP do peer local.
   */
  public static void definirPeer(String nome, int porta) {
    if (nome != null && !nome.trim().isEmpty()) {
      identidadePeer = nome.trim() + " @ :" + porta;
    }
  }

  public static void limparPeer() {
    identidadePeer = "INICIANDO";
  }

  public static void separador(String titulo) {
    String linha = "================================================================================";
    if (CORES) {
      System.out.println("\n" + NEGRITO + CIANO + linha + RESET);
      System.out.println(NEGRITO + BRANCO + "  " + titulo + RESET);
      System.out.println(NEGRITO + CIANO + linha + RESET);
    } else {
      System.out.println("\n" + linha);
      System.out.println("  " + titulo);
      System.out.println(linha);
    }
  }

  public static void sistema(String msg)   { emitir("SISTEMA",   MAGENTA,  msg, false); }
  public static void discovery(String msg) { emitir("DISCOVERY", CIANO,    msg, false); }
  public static void bootstrap(String msg) { emitir("BOOTSTRAP", VERDE,    msg, false); }
  public static void tcpTx(String msg)     { emitir("TCP-TX",    AZUL,     msg, false); }
  public static void tcpRx(String msg)     { emitir("TCP-RX",    CIANO,    msg, false); }
  public static void udpTx(String msg)     { emitir("UDP-TX",    VERDE,    msg, false); }
  public static void udpRx(String msg)     { emitir("UDP-RX",    VERDE,    msg, false); }
  public static void confirm(String msg)   { emitir("CONFIRM",   VERDE,    msg, false); }
  public static void estrutura(String msg) { emitir("ESTRUTURA", AMARELO,  msg, false); }
  public static void aviso(String msg)     { emitir("AVISO",     AMARELO,  msg, false); }
  public static void queda(String msg)     { emitir("QUEDA",     VERMELHO, msg, true);  }
  public static void erro(String msg)      { emitir("ERRO",      VERMELHO, msg, true);  }

  private static synchronized void emitir(String categoria, String cor, String msg, boolean err) {
    String hora = LocalTime.now().format(FMT);
    String tagPad = String.format("%-9s", categoria);
    String peerPad = String.format("%-18s", identidadePeer);
    String linha;
    if (CORES) {
      linha = CINZA + "[" + hora + "]" + RESET + " "
          + NEGRITO + BRANCO + "[" + peerPad + "]" + RESET + " "
          + NEGRITO + cor + "[" + tagPad + "]" + RESET + " "
          + msg;
    } else {
      linha = "[" + hora + "] [" + peerPad + "] [" + tagPad + "] " + msg;
    }
    if (err) {
      System.err.println(linha);
    } else {
      System.out.println(linha);
    }
  }
}
