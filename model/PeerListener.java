/*****************************************************************
* Autor..............: Iury Ramos Sodre
* Matricula..........: 202310440
* Disciplina.........: Sistemas Distribuidos (UESB)
* Nome...............: PeerListener
* Funcao.............: Interface Observer para notificar a interface grafica JavaFX
*                      sobre mensagens recebidas, ticks e mudancas na estrutura P2P.
*****************************************************************/

package model;

/**
 * Callback de eventos da camada P2P para a interface grafica ({@code ClienteGUI}).
 */
public interface PeerListener {

  void onMessageReceived(String idMensagem, String destino, MembroInfo remetente, String mensagem,
      boolean isPrivate, boolean isVisualizacaoUnica);

  void onTickReceived(String idMensagem, int status, String nomeConfirmou);

  void onEstruturaAtualizada();

  default void onEventoGrupo(String nomeGrupo, String mensagemSistema) {}
}
