@ApplicationModule(allowedDependencies = {"customer", "identity", "ledger", "audit", "shared :: error", "shared :: web"})
package com.bap.bank.account;

import org.springframework.modulith.ApplicationModule;
