package vosor.server.negotiate.application;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static vosor.server.negotiate.application.ContractService.downloadName;

class ContractServiceTests {

	@Test
	void downloadNameIsSafeAndHasVerifiedExtension() {
		assertThat(downloadName("Hợp đồng.PDF", "contract/1/a.pdf")).isEqualTo("Hợp đồng.PDF");
		assertThat(downloadName("hop-dong.exe", "contract/1/a.docx")).isEqualTo("hop-dong.exe.docx");
		assertThat(downloadName("C:\\Users\\a/hop\r\ndong\u202E.pdf", "contract/1/a.pdf")).isEqualTo("hopdong.pdf");
		assertThat(downloadName("thu-muc/", "contract/1/a.pdf")).isEqualTo("hop-dong.pdf");
	}

}
