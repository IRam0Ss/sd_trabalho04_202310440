/*****************************************************************
* Autor..............: Iury Ramos Sodre
* Matricula..........: 202310440
* Disciplina.........: Sistemas Distribuidos (UESB)
* Nome...............: MembroInfo
* Funcao.............: Representa um peer/membro da rede com dados de contato direto (nome, IP, porta).
*****************************************************************/

package model;

import java.io.Serializable;

/**
 * Entidade que armazena a identidade e o endpoint de rede de um peer.
 * A mesma porta e utilizada para TCP (controle) e UDP (chat).
 */
public class MembroInfo implements Serializable {

  private static final long serialVersionUID = 1L;

  private final String nome;
  private String ip;
  private final int porta;

  public MembroInfo(String nome, String ip, int porta) {
    this.nome = (nome != null) ? nome.trim() : "";
    this.ip = (ip != null && !ip.trim().isEmpty()) ? ip.trim() : "127.0.0.1";
    this.porta = porta;
  }

  public String getNome() {
    return nome;
  }

  public String getIp() {
    return ip;
  }

  public void setIp(String ip) {
    if (ip != null && !ip.trim().isEmpty()) {
      this.ip = ip.trim();
    }
  }

  public int getPorta() {
    return porta;
  }

  public MembroInfo copiar() {
    return new MembroInfo(this.nome, this.ip, this.porta);
  }

  public static String normalizar(String s) {
    return (s == null) ? "" : s.trim().toLowerCase();
  }

  @Override
  public String toString() {
    return nome + " (" + ip + ":" + porta + ")";
  }

  @Override
  public boolean equals(Object obj) {
    if (this == obj) return true;
    if (!(obj instanceof MembroInfo)) return false;
    MembroInfo outro = (MembroInfo) obj;
    return normalizar(this.nome).equals(normalizar(outro.nome));
  }

  @Override
  public int hashCode() {
    return normalizar(this.nome).hashCode();
  }
}
