// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import AuthenticationServices
import CryptoKit
import FirebaseAppCheck
import FirebaseCore
import GoogleSignIn
import LocalAuthentication
import shared
import UIKit

/// The iOS pieces of sign-in that the shared code calls through `IosCredentialBridge`: the Google Sign-In SDK, Sign in
/// with Apple, passkeys (iOS 16 and later), and Firebase App Check. Errors reach Kotlin as "cancelled",
/// "unsupported", or "failed:<Domain>:<code>" with an optional ":nolock" (see `errorCode`). Nothing else about an
/// error leaves this file: its description and user info can hold personal data.
final class NativeAuth: NSObject, IosCredentialBridge {
	/// The iOS OAuth client ID from Info.plist (`GIDClientID`, set by `GOOGLE_IOS_CLIENT_ID`); empty hides Google.
	private let googleClientID = (Bundle.main.object(forInfoDictionaryKey: "GIDClientID") as? String) ?? ""
	private var appleSignIn: AuthorizationRequest?
	private var passkeyRequest: AuthorizationRequest?

	var googleAvailable: Bool { !googleClientID.isEmpty }
	// Off until the paid Apple Developer account provides the Sign in with Apple capability.
	var appleAvailable: Bool { false }
	var passkeysAvailable: Bool {
		if #available(iOS 16.0, *) { return relyingParty != nil }
		return false
	}

	/// The passkey domain (the backend's `WEBAUTHN_RP_ID`), from Info.plist `BraindancePasskeyDomain`.
	private var relyingParty: String? {
		(Bundle.main.object(forInfoDictionaryKey: "BraindancePasskeyDomain") as? String).flatMap { $0.isEmpty ? nil : $0 }
	}

	// MARK: Google

	func signInWithGoogle(nonce: String, completion: @escaping (String?, String?, String?) -> Void) {
		guard googleAvailable, let presenter = Self.topViewController() else {
			completion(nil, nil, "unsupported")
			return
		}
		GIDSignIn.sharedInstance.configuration = GIDConfiguration(clientID: googleClientID)
		GIDSignIn.sharedInstance.signIn(withPresenting: presenter, hint: nil, additionalScopes: nil, nonce: nonce) { result, error in
			if let error {
				completion(nil, nil, Self.errorCode(error))
				return
			}
			guard let token = result?.user.idToken?.tokenString else {
				completion(nil, nil, "failed:Response:0")
				return
			}
			completion(token, result?.user.profile?.name, nil)
		}
	}

	// MARK: Apple

	/// Apple receives the SHA-256 (lowercase hex) of the backend's nonce; the backend compares the two.
	func signInWithApple(nonce: String, completion: @escaping (String?, String?, String?) -> Void) {
		let request = ASAuthorizationAppleIDProvider().createRequest()
		request.requestedScopes = [.fullName, .email]
		request.nonce = SHA256.hash(data: Data(nonce.utf8)).map { String(format: "%02x", $0) }.joined()
		appleSignIn = AuthorizationRequest(requests: [request]) { [weak self] result in
			self?.appleSignIn = nil
			switch result {
			case .success(let authorization):
				guard
					let credential = authorization.credential as? ASAuthorizationAppleIDCredential,
					let data = credential.identityToken,
					let token = String(data: data, encoding: .utf8)
				else {
					completion(nil, nil, "failed:Response:0")
					return
				}
				// Apple sends the name only on the first sign-in.
				let name = credential.fullName.map { PersonNameComponentsFormatter().string(from: $0) }
				completion(token, name?.isEmpty == false ? name : nil, nil)
			case .failure(let error):
				completion(nil, nil, Self.errorCode(error))
			}
		}
		appleSignIn?.start()
	}

	// MARK: Passkeys

	func getPasskey(optionsJson: String, completion: @escaping (String?, String?) -> Void) {
		guard #available(iOS 16.0, *), let options = Self.json(optionsJson), let challenge = Self.data(options["challenge"]),
		      let rpID = (options["rpId"] as? String) ?? relyingParty
		else {
			completion(nil, "unsupported")
			return
		}
		let provider = ASAuthorizationPlatformPublicKeyCredentialProvider(relyingPartyIdentifier: rpID)
		let request = provider.createCredentialAssertionRequest(challenge: challenge)
		request.userVerificationPreference = .required
		request.allowedCredentials = ((options["allowCredentials"] as? [[String: Any]]) ?? []).compactMap {
			Self.data($0["id"]).map(ASAuthorizationPlatformPublicKeyCredentialDescriptor.init(credentialID:))
		}
		runPasskey(request, completion: completion) { credential in
			guard let assertion = credential as? ASAuthorizationPlatformPublicKeyCredentialAssertion else { return nil }
			var response: [String: Any] = [
				"clientDataJSON": Self.base64url(assertion.rawClientDataJSON),
				"authenticatorData": Self.base64url(assertion.rawAuthenticatorData),
				"signature": Self.base64url(assertion.signature),
			]
			if let user = assertion.userID { response["userHandle"] = Self.base64url(user) }
			return Self.credentialJSON(id: assertion.credentialID, response: response)
		}
	}

	func createPasskey(optionsJson: String, completion: @escaping (String?, String?) -> Void) {
		guard #available(iOS 16.0, *) else {
			completion(nil, "unsupported")
			return
		}
		// Options the app cannot read are a failure to report, not a device that lacks passkeys.
		guard let options = Self.json(optionsJson), let challenge = Self.data(options["challenge"]),
		      let user = options["user"] as? [String: Any], let userID = Self.data(user["id"]),
		      let rpID = ((options["rp"] as? [String: Any])?["id"] as? String) ?? relyingParty
		else {
			completion(nil, "failed:Options:0")
			return
		}
		let provider = ASAuthorizationPlatformPublicKeyCredentialProvider(relyingPartyIdentifier: rpID)
		let request = provider.createCredentialRegistrationRequest(
			challenge: challenge,
			name: (user["name"] as? String) ?? "Braindance",
			userID: userID
		)
		request.userVerificationPreference = .required
		runPasskey(request, namesMissingPasscode: true, completion: completion) { credential in
			guard let registration = credential as? ASAuthorizationPlatformPublicKeyCredentialRegistration,
			      let attestation = registration.rawAttestationObject
			else { return nil }
			return Self.credentialJSON(
				id: registration.credentialID,
				response: [
					"clientDataJSON": Self.base64url(registration.rawClientDataJSON),
					"attestationObject": Self.base64url(attestation),
					"transports": ["internal", "hybrid"],
				]
			)
		}
	}

	private func runPasskey(
		_ request: ASAuthorizationRequest,
		namesMissingPasscode: Bool = false,
		completion: @escaping (String?, String?) -> Void,
		encode: @escaping (ASAuthorizationCredential) -> String?
	) {
		passkeyRequest = AuthorizationRequest(requests: [request]) { [weak self] result in
			self?.passkeyRequest = nil
			switch result {
			case .success(let authorization):
				if let json = encode(authorization.credential) { completion(json, nil) } else { completion(nil, "failed:Response:0") }
			case .failure(let error):
				completion(nil, Self.errorCode(error, namesMissingPasscode: namesMissingPasscode))
			}
		}
		passkeyRequest?.start()
	}

	// MARK: App Check

	func appCheckToken(limitedUse: Bool, completion: @escaping (String?) -> Void) {
		guard FirebaseApp.app() != nil else {
			completion(nil)
			return
		}
		let handler: (AppCheckToken?, Error?) -> Void = { token, _ in completion(token?.token) }
		if limitedUse {
			AppCheck.appCheck().limitedUseToken(completion: handler)
		} else {
			AppCheck.appCheck().token(forcingRefresh: false, completion: handler)
		}
	}

	// MARK: Helpers

	/// The error as the bridge reports it: "cancelled" when the person closed the sheet, otherwise
	/// "failed:<Domain>:<code>" with a domain from a fixed list and only the numeric code. With `namesMissingPasscode`,
	/// ":nolock" is added when the device has no passcode, which stops iOS from saving a passkey.
	private static func errorCode(_ error: Error, namesMissingPasscode: Bool = false) -> String {
		let nsError = error as NSError
		let domain: String
		switch nsError.domain {
		case ASAuthorizationError.errorDomain:
			if nsError.code == ASAuthorizationError.canceled.rawValue { return "cancelled" }
			domain = "ASAuthorization"
		case GIDSignInError.errorDomain:
			if nsError.code == GIDSignInError.canceled.rawValue { return "cancelled" }
			domain = "GIDSignIn"
		case NSURLErrorDomain:
			domain = "NSURL"
		default:
			domain = "Other"
		}
		// The parser in Kotlin takes up to six digits.
		let code = nsError.code.magnitude <= 999_999 ? nsError.code : 0
		let noPasscode = namesMissingPasscode && !LAContext().canEvaluatePolicy(.deviceOwnerAuthentication, error: nil)
		return "failed:\(domain):\(code)" + (noPasscode ? ":nolock" : "")
	}

	private static func json(_ text: String) -> [String: Any]? {
		(try? JSONSerialization.jsonObject(with: Data(text.utf8))) as? [String: Any]
	}

	private static func data(_ value: Any?) -> Data? {
		guard var text = value as? String else { return nil }
		text = text.replacingOccurrences(of: "-", with: "+").replacingOccurrences(of: "_", with: "/")
		text += String(repeating: "=", count: (4 - text.count % 4) % 4)
		return Data(base64Encoded: text)
	}

	private static func base64url(_ data: Data) -> String {
		data.base64EncodedString()
			.replacingOccurrences(of: "+", with: "-")
			.replacingOccurrences(of: "/", with: "_")
			.replacingOccurrences(of: "=", with: "")
	}

	/// A WebAuthn `PublicKeyCredential` as JSON, the shape the backend's WebAuthn library reads.
	private static func credentialJSON(id: Data, response: [String: Any]) -> String? {
		let credential: [String: Any] = [
			"id": base64url(id),
			"rawId": base64url(id),
			"type": "public-key",
			"authenticatorAttachment": "platform",
			"response": response,
			"clientExtensionResults": [String: Any](),
		]
		guard let data = try? JSONSerialization.data(withJSONObject: credential) else { return nil }
		return String(data: data, encoding: .utf8)
	}

	static func topViewController() -> UIViewController? {
		let window = UIApplication.shared.connectedScenes
			.compactMap { ($0 as? UIWindowScene)?.keyWindow }
			.first
		var top = window?.rootViewController
		while let presented = top?.presentedViewController { top = presented }
		return top
	}
}

/// Runs one AuthenticationServices request and reports its outcome once. Kept alive by its owner until then.
private final class AuthorizationRequest: NSObject, ASAuthorizationControllerDelegate,
	ASAuthorizationControllerPresentationContextProviding
{
	private let controller: ASAuthorizationController
	private let completion: (Result<ASAuthorization, Error>) -> Void

	init(requests: [ASAuthorizationRequest], completion: @escaping (Result<ASAuthorization, Error>) -> Void) {
		controller = ASAuthorizationController(authorizationRequests: requests)
		self.completion = completion
		super.init()
		controller.delegate = self
		controller.presentationContextProvider = self
	}

	func start() { controller.performRequests() }

	func authorizationController(controller _: ASAuthorizationController, didCompleteWithAuthorization authorization: ASAuthorization) {
		completion(.success(authorization))
	}

	func authorizationController(controller _: ASAuthorizationController, didCompleteWithError error: Error) {
		completion(.failure(error))
	}

	func presentationAnchor(for _: ASAuthorizationController) -> ASPresentationAnchor {
		NativeAuth.topViewController()?.view.window ?? ASPresentationAnchor()
	}
}

/// App Attest on devices that support it, DeviceCheck otherwise. Installed before Firebase starts.
final class BraindanceAppCheckFactory: NSObject, AppCheckProviderFactory {
	func createProvider(with app: FirebaseApp) -> AppCheckProvider? {
		if #available(iOS 14.0, *) { return AppAttestProvider(app: app) }
		return DeviceCheckProvider(app: app)
	}
}
