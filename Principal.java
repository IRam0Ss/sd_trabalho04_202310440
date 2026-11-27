/*****************************************************************
* Autor..............: Iury Ramos Sodre
* Matricula..........: 202310440
* Disciplina.........: Sistemas Distribuidos (UESB)
* Nome...............: Principal
* Funcao.............: Ponto de entrada unico do E.D.E.N. P2P (`java Principal`).
*****************************************************************/

import javafx.application.Application;
import utils.LogP2P;
import view.ClienteGUI;

/**
 * Ponto de entrada unico da aplicacao E.D.E.N. em arquitetura Peer-to-Peer (P2P) pura.
 * Cada instancia executada via {@code java Principal} e um peer completo (cliente + servidor)
 * com interface grafica JavaFX e copia local sincronizada da estrutura de controle.
 */
public class Principal {

  public static void main(String[] args) {
    System.setProperty("java.net.preferIPv4Stack", "true");
    LogP2P.sistema("Iniciando aplicacao E.D.E.N. P2P (JavaFX)...");
    Runtime.getRuntime().addShutdownHook(new Thread(() -> {
      LogP2P.sistema("Sinal de encerramento (SIGINT/fechamento) interceptado. Notificando peers...");
      ClienteGUI.executarShutdownHook();
    }, "Thread-Peer-ShutdownHook"));
    Application.launch(ClienteGUI.class, args);
  }
}
