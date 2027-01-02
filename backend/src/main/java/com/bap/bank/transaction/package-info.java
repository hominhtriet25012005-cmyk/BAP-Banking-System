@ApplicationModule(allowedDependencies = {"account", "ledger", "audit", "identity", "shared :: error", "shared :: web"})
package com.bap.bank.transaction;

import org.springframework.modulith.ApplicationModule;
