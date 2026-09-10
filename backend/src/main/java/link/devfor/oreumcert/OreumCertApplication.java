package link.devfor.oreumcert;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class OreumCertApplication {

	public static void main(String[] args) {
		SpringApplication.run(OreumCertApplication.class, args);
	}

}
