package br.tesouraria.siafi.app;

import br.tesouraria.siafi.app.ui.SiafiAutomationHubApplication;
import br.tesouraria.siafi.core.conexao.LogErros;
import br.tesouraria.siafi.core.local.PastaLocal;

public final class Main {
    private Main() {}

    public static void main(String[] args) {
        // Antes de abrir o banco: traz os dados da pasta das versões antigas (siafi-liq), se ainda não vieram.
        if (PastaLocal.migrar() == PastaLocal.Migracao.FALHOU) {
            LogErros.padrao().registrar("PASTA_LOCAL_NAO_COPIADA", null);
        }
        SiafiAutomationHubApplication.iniciar(args);
    }
}
