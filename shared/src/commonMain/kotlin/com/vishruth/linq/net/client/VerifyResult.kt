package com.vishruth.linq.net.client

/** Outcome of `GET /verify` (see [com.vishruth.linq.net.ServerProof]). */
sealed interface VerifyResult {
    /** The host proved it holds this phone's token hash: it is the paired laptop. */
    data object Verified : VerifyResult

    /** Something answered, but it is not the paired laptop (wrong proof, unknown device, not Linq). */
    data object WrongServer : VerifyResult

    /** Nothing answered in time (or it is busy); try again later. */
    data object Unreachable : VerifyResult
}
