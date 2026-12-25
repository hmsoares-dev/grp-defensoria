package br.gov.sp.defensoria.grp;

import java.util.TimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class GrpApplication {

    /**
     * "Hoje" no GRP é sempre o dia em São Paulo. Um servidor costuma rodar em UTC, e das 21h à meia-noite ele já
     * estaria no dia seguinte: vencimentos, competência e "posição em" sairiam errados.
     */
    public static final String FUSO = "America/Sao_Paulo";

    static {
        TimeZone.setDefault(TimeZone.getTimeZone(FUSO));
    }

    public static void main(String[] args) {
        SpringApplication.run(GrpApplication.class, args);
    }
}
