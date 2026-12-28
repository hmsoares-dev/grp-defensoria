/**
 * Portal do fornecedor: a empresa contratada envia a nota fiscal e as certidões e, quando a Defensoria liberar,
 * consulta os pagamentos. Quem usa não é servidor: tem login próprio (e-mail e senha) e só alcança /api/v1/portal/**.
 */
@org.springframework.modulith.ApplicationModule(displayName = "Portal do fornecedor")
package br.gov.sp.defensoria.grp.portal;
