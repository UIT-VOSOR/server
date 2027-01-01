package vosor.server.portfolio.application;

import vosor.server.portfolio.application.port.PackageRepository.PackageData;

/** Package cùng tài khoản sở hữu. */
public record PackageDetails(long ownerAccountId, PackageData data) {
}
