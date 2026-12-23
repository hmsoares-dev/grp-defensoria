package br.gov.sp.defensoria.grp.receita;

/**
 * O que a Receita precisa saber do Orçamento: se a LOA do exercício já foi publicada. Quem responde é o módulo
 * de Orçamento, que já depende da Receita (assim os módulos não ficam dependendo um do outro em círculo).
 */
public interface LoaPublicada {

    boolean publicada(int exercicio);
}
