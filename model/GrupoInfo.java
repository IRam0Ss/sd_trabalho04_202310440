/*****************************************************************
* Autor..............: Iury Ramos Sodre
* Matricula..........: 202310440
* Disciplina.........: Sistemas Distribuidos (UESB)
* Nome...............: GrupoInfo
* Funcao.............: Estrutura de dados secundaria (membros de um grupo com IP e porta).
*****************************************************************/

package model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Representa um grupo na estrutura de controle P2P e a lista ordenada de seus membros.
 */
public class GrupoInfo implements Serializable {

  private static final long serialVersionUID = 1L;

  private final String nomeGrupo;
  private final Map<String, MembroInfo> membros = new LinkedHashMap<>();

  public GrupoInfo(String nomeGrupo) {
    this.nomeGrupo = nomeGrupo.trim();
  }

  public String getNomeGrupo() {
    return nomeGrupo;
  }

  /**
   * Adiciona membro ao grupo de forma idempotente (nao duplica se ja existir).
   *
   * @param membro Informacoes de contato do membro a ser adicionado.
   * @return {@code true} se o membro ainda nao fazia parte do grupo.
   */
  public boolean adicionarMembro(MembroInfo membro) {
    if (membro == null || membro.getNome().isEmpty()) return false;
    String k = MembroInfo.normalizar(membro.getNome());
    if (membros.containsKey(k)) {
      membros.put(k, membro.copiar());
      return false;
    }
    membros.put(k, membro.copiar());
    return true;
  }

  public boolean removerMembro(String nomeMembro) {
    if (nomeMembro == null) return false;
    return membros.remove(MembroInfo.normalizar(nomeMembro)) != null;
  }

  public boolean contemMembro(String nomeMembro) {
    if (nomeMembro == null) return false;
    return membros.containsKey(MembroInfo.normalizar(nomeMembro));
  }

  public boolean isVazio() {
    return membros.isEmpty();
  }

  public List<MembroInfo> listarMembros() {
    List<MembroInfo> lista = new ArrayList<>();
    for (MembroInfo m : membros.values()) {
      lista.add(m.copiar());
    }
    return lista;
  }

  public GrupoInfo copiar() {
    GrupoInfo copia = new GrupoInfo(this.nomeGrupo);
    for (Map.Entry<String, MembroInfo> e : this.membros.entrySet()) {
      copia.membros.put(e.getKey(), e.getValue().copiar());
    }
    return copia;
  }
}
