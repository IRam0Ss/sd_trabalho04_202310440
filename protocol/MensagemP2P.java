/*****************************************************************
* Autor..............: Iury Ramos Sodre
* Matricula..........: 202310440
* Disciplina.........: Sistemas Distribuidos (UESB)
* Nome...............: MensagemP2P
* Funcao.............: Envelope serializavel unico para comunicacao TCP (controle)
*                      e UDP (chat e confirmacoes) entre peers.
*****************************************************************/

package protocol;

import java.io.Serializable;
import java.util.UUID;

import model.EstruturaControle;
import model.MembroInfo;

/**
 * Unidade de dados (APDU) trocada diretamente entre peers.
 */
public class MensagemP2P implements Serializable {

  private static final long serialVersionUID = 1L;

  private final TipoMensagem tipo;
  private String idMensagem;
  private String remetente;
  private String destinatario;
  private String nomeGrupo;
  private String texto;
  private boolean visualizacaoUnica;
  private int statusConfirm; // 2 = Entregue, 3 = Lido
  private boolean aceito;
  private MembroInfo membro;
  private EstruturaControle snapshot;

  private MensagemP2P(TipoMensagem tipo) {
    this.tipo = tipo;
  }

  // --- Fabricas TCP (Controle) ---

  public static MensagemP2P solicitarEntrada(MembroInfo novo) {
    MensagemP2P m = new MensagemP2P(TipoMensagem.SOLICITAR_ENTRADA);
    m.remetente = novo.getNome();
    m.membro = novo.copiar();
    return m;
  }

  public static MensagemP2P snapshotResposta(boolean aceito, String remetenteBootstrap, String motivo, EstruturaControle snap) {
    MensagemP2P m = new MensagemP2P(TipoMensagem.SNAPSHOT_RESPOSTA);
    m.aceito = aceito;
    m.remetente = remetenteBootstrap;
    m.texto = motivo;
    m.snapshot = snap;
    return m;
  }

  public static MensagemP2P peerEntrou(MembroInfo novo) {
    MensagemP2P m = new MensagemP2P(TipoMensagem.PEER_ENTROU);
    m.remetente = novo.getNome();
    m.membro = novo.copiar();
    return m;
  }

  public static MensagemP2P criarGrupo(String nomeGrupo, MembroInfo criador) {
    MensagemP2P m = new MensagemP2P(TipoMensagem.CRIAR_GRUPO);
    m.nomeGrupo = nomeGrupo;
    m.remetente = criador.getNome();
    m.membro = criador.copiar();
    return m;
  }

  public static MensagemP2P entrarGrupo(String nomeGrupo, MembroInfo membro) {
    MensagemP2P m = new MensagemP2P(TipoMensagem.ENTRAR_GRUPO);
    m.nomeGrupo = nomeGrupo;
    m.remetente = membro.getNome();
    m.membro = membro.copiar();
    return m;
  }

  public static MensagemP2P sairGrupo(String nomeGrupo, String nomeMembro) {
    MensagemP2P m = new MensagemP2P(TipoMensagem.SAIR_GRUPO);
    m.nomeGrupo = nomeGrupo;
    m.remetente = nomeMembro;
    return m;
  }

  public static MensagemP2P bloquear(String origem, String alvo) {
    MensagemP2P m = new MensagemP2P(TipoMensagem.BLOQUEAR);
    m.remetente = origem;
    m.destinatario = alvo;
    return m;
  }

  public static MensagemP2P desbloquear(String origem, String alvo) {
    MensagemP2P m = new MensagemP2P(TipoMensagem.DESBLOQUEAR);
    m.remetente = origem;
    m.destinatario = alvo;
    return m;
  }

  public static MensagemP2P peerSaiu(String nomePeer, String motivo) {
    MensagemP2P m = new MensagemP2P(TipoMensagem.PEER_SAIU);
    m.remetente = nomePeer;
    m.texto = motivo;
    return m;
  }

  public static MensagemP2P ping(String remetente) {
    MensagemP2P m = new MensagemP2P(TipoMensagem.PING);
    m.remetente = remetente;
    return m;
  }

  public static MensagemP2P pong(String remetente) {
    MensagemP2P m = new MensagemP2P(TipoMensagem.PONG);
    m.remetente = remetente;
    return m;
  }

  // --- Fabricas UDP (Chat e Recibos) ---

  public static MensagemP2P chatGrupo(String grupo, MembroInfo autor, String texto, boolean vu) {
    MensagemP2P m = new MensagemP2P(TipoMensagem.CHAT_GRUPO);
    m.idMensagem = UUID.randomUUID().toString();
    m.nomeGrupo = grupo;
    m.remetente = autor.getNome();
    m.membro = autor.copiar();
    m.texto = texto;
    m.visualizacaoUnica = vu;
    return m;
  }

  public static MensagemP2P chatPrivado(String destinatario, MembroInfo autor, String texto, boolean vu) {
    MensagemP2P m = new MensagemP2P(TipoMensagem.CHAT_PRIVADO);
    m.idMensagem = UUID.randomUUID().toString();
    m.destinatario = destinatario;
    m.remetente = autor.getNome();
    m.membro = autor.copiar();
    m.texto = texto;
    m.visualizacaoUnica = vu;
    return m;
  }

  public static MensagemP2P confirm(String idMensagem, int status, String confirmador, String escopo) {
    MensagemP2P m = new MensagemP2P(TipoMensagem.CONFIRM);
    m.idMensagem = idMensagem;
    m.statusConfirm = status;
    m.remetente = confirmador;
    m.nomeGrupo = escopo;
    return m;
  }

  // --- Getters ---

  public TipoMensagem getTipo() { return tipo; }
  public String getIdMensagem() { return idMensagem; }
  public String getRemetente() { return remetente; }
  public String getDestinatario() { return destinatario; }
  public String getNomeGrupo() { return nomeGrupo; }
  public String getTexto() { return texto; }
  public boolean isVisualizacaoUnica() { return visualizacaoUnica; }
  public int getStatusConfirm() { return statusConfirm; }
  public boolean isAceito() { return aceito; }
  public MembroInfo getMembro() { return membro; }
  public EstruturaControle getSnapshot() { return snapshot; }
}
