package de.flogehring.peelserver;

import de.flogehring.peelserver.impl.run.PeelScriptWorker;
import de.flogehring.peelserver.impl.run.PlaygroundAnalysisWorker;
import de.flogehring.peelserver.impl.worker.WorkerServer;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;

@SpringBootApplication
public class PeelserverApplication {

	public static void main(String[] args) throws IOException {
		if (args.length == 3 && args[0].equals("--peel-script-worker")) {
			PeelScriptWorker.main(Arrays.copyOfRange(args, 1, args.length));
			return;
		}
		if (args.length == 3 && args[0].equals("--peel-analysis-worker")) {
			PlaygroundAnalysisWorker.main(Arrays.copyOfRange(args, 1, args.length));
			return;
		}
		if (args.length == 2 && args[0].equals("--peel-compute-worker")) {
			WorkerServer.run(Path.of(args[1]));
			return;
		}
		SpringApplication.run(PeelserverApplication.class, args);
	}

}
