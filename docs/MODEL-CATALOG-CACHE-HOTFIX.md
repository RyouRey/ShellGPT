# Model catalog cache hotfix

The startup screenshot shows the account token is still stored, but the model catalog request returns HTTP 400. The ViewModel had treated this as a session restoration failure and left `selectedModel` blank.

This patch:
- Persists the last successfully loaded model catalog and selected model in app-private SharedPreferences.
- On startup, immediately restores the cached catalog and selected model while attempting a fresh catalog request.
- If the model-list endpoint returns an error, retains the saved account and uses the last known model list instead of presenting the problem as a login failure.
- Keeps access/refresh/id tokens exclusively in EncryptedSharedPreferences; no credentials are copied into the model cache.
- Does not suppress the underlying model-catalog failure; status text reports that the cached catalog is being used.

Important: This is a resilience workaround. It does not fix the upstream HTTP 400 from the model-list endpoint. If the cached model is no longer accepted by the API, a fresh catalog response is still required. This archive has not been built or runtime-tested in Code On The Go.
