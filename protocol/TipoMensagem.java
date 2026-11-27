/*****************************************************************
* Autor..............: Iury Ramos Sodre
* Matricula..........: 202310440
* Disciplina.........: Sistemas Distribuidos (UESB)
* Nome...............: TipoMensagem
* Funcao.............: Enumeracao dos tipos de mensagens do protocolo P2P
*                      (controle via TCP e mensageria/confirmacoes via UDP).
*****************************************************************/

package protocol;

import java.io.Serializable;

/**
 * Tipos de mensagens trafegadas diretamente entre peers da rede E.D.E.N. P2P.
 */
public enum TipoMensagem implements Serializable {
  // Controle e sincronizacao via TCP
  SOLICITAR_ENTRADA,
  SNAPSHOT_RESPOSTA,
  PEER_ENTROU,
  CRIAR_GRUPO,
  ENTRAR_GRUPO,
  SAIR_GRUPO,
  BLOQUEAR,
  DESBLOQUEAR,
  PEER_SAIU,
  PING,
  PONG,

  // Mensageria em tempo real e ticks via UDP
  CHAT_GRUPO,
  CHAT_PRIVADO,
  CONFIRM
}
