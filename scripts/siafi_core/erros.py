class ParouNoSiafi(Exception):
    """O script parou: diz onde parou e o que o SIAFI respondeu. Nunca repetir o passo sozinho."""

    def __init__(self, tela: str, passo: str, mensagem: str):
        self.tela = tela
        self.passo = passo
        self.mensagem = mensagem
        super().__init__(f"Parou em {tela}, passo '{passo}': {mensagem}")
