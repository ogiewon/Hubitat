/*
*
*   File: pushover-notifications.groovy
*   Platform: Hubitat
*   Modification History:
*       Date       Who                   What
*       2018-03-11 Dan Ogorchock         Modified/Simplified for Hubitat
*       2018-03-23 Stephan Hackett       Added new preferences/features
*       2018-08-02 Dan and Stephan       Add contentType/requestContentType to httpPost calls (for FW v1.2.1)
*       2020-01-25 Dan Ogorchock         Added ImportURL Metadata & Minor code cleanup - no functionality changest
*       2020-08-13 Steven Dale (tmleafs) Added title and sound options from the message. encase your title in ^^ sound in ##, added default title to preferences
*       2020-09-23 Dan Ogorchock         Added support for [HTML] formatting of messages
*       2020-09-27 @s1godfrey            Added device name option from the message.  Encase your device name in **, e.g. "[L]*MyPhone*This is a test!"
*       2021-11-16 @Tsaaek               Added supplementary URL.  Encase your URL in §§, e.g. "[L]§http://example.com§ ¤Example¤This is a test!"
*       2021-11-16 @Tsaaek               Added supplementary URL Title  Encase your URL Title in ¤¤, e.g. "[L]§http://example.com§ ¤Example¤This is a test!"
*       2022-08-26 @Seattle              Added [OPEN] and [CLOSE] text substitutions for "<" and ">" as HSM was stripping those characters out
*       2022-10-05 Dan Ogorchock         Added option to enable/disable debug logging
*       2022-12-04 Neerav Modi           Added support for new Priority [S] for Lowest Priority (-2) see https://pushover.net/api#priority for details
*       2024-07-29 @woodsby              Added image URL support - based on code posted by @younes.  Encase your URL in ¨¨, e.g. "¨http://example.com/example.jpeg¨"
*       2024-08-16 Dan Ogorchock         Fixed typo for 'deviceName' found in the 20240729 version
*       2024-08-17 Dan Ogorchock         Corrected function prototype for 'speak()' command to avoid runtime error when optional args are submitted
*       2024-09-27 @ritchierich          Added support for carriage returns by entering '\n' within the message
*       2025-01-10 @garz                 Added ability to include Emergency RETRY Interval (&...&) and EXPIRE timeout (%...%) embedded in the message.
*       2025-01-12 Dan Ogorchock         Changed embeeded character as follows - Emergency RETRY Interval (©...©) and EXPIRE timeout (™...™) - to prevent conflicts in Rule Machine
*       2025-03-17 @hubitrep             Rearchitected use of Pushover API to prevent throttling - implemented caching of Pushover Devices and Sounds lists
*       2025-08-05 @neerav.modi          Fix Emergency retry/expire and TTL, added new style of embedding options
*       2026-01-21 Dan Ogorchock         Minor code cleanup, update version number, minor bug fixes, added usage to the comments section
*       2026-01-26 Dan Ogorchock         Added "ALL" to list of Pushover Devices, since there is no way to unselect a device once selected
*       2026-02-01 @hubitrep             Call sendEvent() when message is sent to Pushover, allowing other automations to pick it up from this device.
*       2026-02-02 Dan Ogorchock         Minor code cleanup and logic improvements
*       2026-02-03 @hubitrep             Various minor code fixes
*       2026-02-07 Dan Ogorchock         Code optimized: Pre-compiled regex patterns for faster message processing, StringBuilder for HTTP body construction, Optimized string operations, Reduced redundant method calls
*       2026-03-04 @hubitrep             Added Emergency acknowledgement receipt polling and callback URL features
*       2026-05-22 @hubitrep             Always supply retry/expire for Emergency (priority=2) messages, falling back to defaults (60/900) when unset, to avoid Pushover HTTP 400 "expire must be supplied with priority=2"
*       2026-05-22 @hubitrep             Guard null/blank custom HTML open/close chars in [HTML] processing to prevent NullPointerException (and message corruption) when those preferences were never persisted
*       2026-10-06 @hubitrep             Emergency ack polling now survives transient errors: a 5xx/429/timeout retries (bounded by a consecutive-error cap) and keeps the receipt, instead of silently abandoning polling on the first blip. A 404 (receipt gone) is terminal
*       2026-11-26 @neerav.modi          Fix 400 error in deviceNotification() from unquoted multipart boundary
*       2026-12-11 @hubitrep             Network errors no longer escape (the device page keeps its preferences); a non-image attachment sends the text alone; formatting codes no longer swallow or leak text; an over-long URL goes into the message instead of losing it; the limit attributes update from every reply; limitResetDate uses a 12-hour clock; text messages end with the multipart closing delimiter
*       2026-12-12 @hubitrep             After a 429 (monthly quota used up), sends are held until the quota resets instead of being refused one by one; getMsgLimits showing messages left lifts the hold
*       2026-12-24 @hubitrep             Optional encrypted storage for the API and User keys, off by default; turning it off writes the keys back to their settings, so switching to another Pushover driver still works
*
*   Inspired by original work for SmartThings by: Zachary Priddy, https://zpriddy.com, me@zpriddy.com
*
*  Copyright 2018 Dan Ogorchock
*
*  Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
*  in compliance with the License. You may obtain a copy of the License at:
*
*      http://www.apache.org/licenses/LICENSE-2.0
*
*  Unless required by applicable law or agreed to in writing, software distributed under the License is distributed
*  on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License
*  for the specific language governing permissions and limitations under the License.
*
*  Usage:
*      Priority still works the same [E] , [H] , [N] , [L] , [S] -- Must be at the beginning
*      [HTML] -- flags the message as an HTML message
*      [TITLE=messagetitle] -- message title (equivalent to ^messagetitle^)
*      [SOUND=soundname] -- custom notification sound (equivalent to #soundname#)
*      [DEVICE=devicename] -- send to specific named Pushover device (equivalent to *devicename*)
*      [URL=http://google.com] -- clickable URL (equivalent to §http://google.com§)
*      [URLTITLE=Google] -- short display name for the URL (equivalent to ¤Google¤)
*      [IMAGE=imageurl] -- url and path to replacement notification icon (equivalent to ¨imageurl¨)
*      [EM.RETRY=x] -- for emergency priority, how often does it get "sent" in x seconds (equivalent to ©retryinterval©)
*      [EM.EXPIRE=y] -- for emergency priority, when should repeating stop in y seconds, even if not acknowledged (equivalent to ™expirelength™)
*      [EM.POLL=n] -- for emergency priority, poll for acknowledgement every n seconds (default: 30, no equivalent)
*      [EM.CALLBACK=url] -- for emergency priority, URL that Pushover will POST to when acknowledged (no equivalent)
*                           Tip: Use Maker API to create a callback endpoint (e.g. turn on a virtual switch)
*      [SELFDESTRUCT=z] -- auto delete message in z seconds (no equivalent)
*      \n -- line breaks in HTML messages. can also use ≤br≥ using the custom HTML characters feature below.
*
*      Set the custom HTML open and close characters to use additional HTML formatting. The default character is ≤ and ≥ (equivalent to [OPEN] and [CLOSE])
*
*      ≤b≥ and ≤/b≥ -- for bold
*      ≤i≥ and ≤/i≥ -- for italics
*      ≤u≥ and ≤/u≥ -- for underline
*      ≤font color="#FF0000"≥ and ≤/font≥ -- for red colored text
*
*      There is a preference called Testing. Turning this on does all of the formatting above, but does not send the message as HTML. Useful for troubleshooting, testing, or code examples.
*
*      There is a command to get messaging limits and when the limit resets. Can be used in a Rule. The results are stored in custom attributes and are also accessible in Rules.
*/

import java.text.SimpleDateFormat
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import groovyx.net.http.HttpResponseException
import groovy.transform.Field

def version() {return "v1.0.20261224"}

metadata {
    definition (name: "Pushover", namespace: "ogiewon", author: "Dan Ogorchock", importUrl: "https://raw.githubusercontent.com/ogiewon/Hubitat/master/Drivers/pushover-notifications.src/pushover-notifications.groovy", singleThreaded:true) {
        capability "Notification"
        capability "Actuator"
        capability "Speech Synthesis"

		command "getMsgLimits", [
            [name: "Get Messaging Limits", description: "Update the message limits information"]
        ]
		command "cancelEmergencyMessage", [
            [name: "Cancel Emergency Message", description: "Cancel the current emergency message using its receipt"]
        ]

        attribute "emergencyAck","String"
        attribute "notificationText","String"
        attribute "messageLimit","Number"
        attribute "messagesRemaining","Number"
        attribute "limitReset","Number"
        attribute "limitResetDate","String"
        attribute "limitLastUpdated","String"
    }

    preferences {
        // With encryptKeys on, the keys are stored encrypted and their fields cleared on Save; a blank field keeps the stored key
        input name: "apiKey", type: encryptKeys ? "password" : "text", title: "API Key:" + storedKeyHint("apiKey"), description: "Pushover API Key", required: !state.apiKeyEnc
        input name: "userKey", type: encryptKeys ? "password" : "text", title: "User Key:" + storedKeyHint("userKey"), description: "Pushover User Key", required: !state.userKeyEnc
        input name: "encryptKeys", type: "bool", title: "Store the API and User keys encrypted", description: "The keys no longer show on this page or in the device data. Turn this off and Save before switching this device to another driver, such as the built-in Pushover driver, or both keys must be entered again. Encrypted keys can be read only on this hub: after a migration to new hardware, enter them again.", defaultValue: false
        input name: "cacheRefreshInterval", type: "number", title: "Set cache refresh interval (seconds)", description: "Must be high enough to avoid throttling by Pushover API server", required: true, range: "30..10800", defaultValue: 30
       	if (keyFormatIsValid()) {
            def deviceOptions = getCachedDeviceOptions()
            if (deviceOptions) {
                input name: "deviceName", type: "enum", title: "Device Name:", description: "Select ALL to send to all Pushover devices", defaultValue: "ALL", multiple: true, required: false, options: deviceOptions
                input name: "priority", type: "enum", title: "Default Message Priority (Blank = NORMAL):", description: "", defaultValue: "0", options:[["-1":"LOW"], ["0":"NORMAL"], ["1":"HIGH"]]
                def soundOptions = getCachedSoundOptions()
                input name: "sound", type: "enum", title: "Notification Sound (Blank = App Default):", description: "", options: soundOptions
                input name: "url", type: "text", title: "Supplementary URL:", description: ""
                input name: "urlTitle", type: "text", title: "URL Title:", description: ""
                input name: "ttl", type: "number", title: "Message Auto Delete After, in seconds", description: "Number of seconds message will live, before being deleted automatically.  Applies ONLY to Non-Emergency messages."
                input name: "retry", type: "number", title: "Emergency Retry Interval in seconds:(minimum: 30)", description: "Applies to Emergency Requests Only", defaultValue: 60
                input name: "expire", type: "number", title: "Emergency Auto Expire After in seconds:(maximum: 10800)", description: "Applies to Emergency Requests Only", defaultValue: 900
                input name: "emPollInterval", type: "number", title: "Emergency Ack Poll Interval in seconds:(minimum: 30, 0 = disabled)", description: "How often to poll Pushover for Emergency message acknowledgement. Set to 0 to disable polling.", defaultValue: 0, range: "0..300"
                input name: "emCallbackUrl", type: "text", title: "Emergency Callback URL:", description: "URL that Pushover will POST to when emergency is acknowledged. Use Maker API to create endpoint (e.g. turn on a virtual switch). Leave blank to disable."
            }
    	}
		input name: "htmlOpen", type: "text", title: "HTML tag < character: ", description: "HE cleanses < and > characters from text input boxes.  Use this character or sequence as a substitute. (default: ≤) Ensure this is different from what is defined as >", defaultValue: "≤"
		input name: "htmlClose", type: "text", title: "HTML tag > character: ", description: "HE cleanses < and > characters from text input boxes.  Use this character or sequence as a substitute. (default: ≥) Ensure this is different from what is defined as <", defaultValue: "≥"
		input name: "logEnable", type: "bool", title: "Enable debug logging", defaultValue: true
		input name: "testingEnable", type: "bool", title: "Testing mode?  Sends messages with HTML markup as plain text.", defaultValue: false
	}
}

// ========================================
// PRE-COMPILED REGEX PATTERNS (OPTIMIZATION)
// Using @Field for Hubitat compatibility
// ========================================
import java.util.regex.Pattern

@Field static final String LIMIT_DATE_FORMAT = "dd MMM yyyy, hh:mm a"
@Field static final Pattern TITLE_PATTERN = ~/((\^)(.*?)\^|(\[TITLE=)(.*?)\])/
@Field static final Pattern SOUND_PATTERN = ~/\#([A-Za-z0-9_\-]{1,20})\#/
@Field static final Pattern SOUND_BRACKET_PATTERN = ~/\[SOUND=(.*?)\]/
@Field static final Pattern DEVICE_PATTERN = ~/((\*)(.*?)\*|(\[DEVICE=)(.*?)\])/
@Field static final Pattern URL_PATTERN = ~/((\§)(.*?)\§|(\[URL=)(.*?)\])/
@Field static final Pattern URLTITLE_PATTERN = ~/((\¤)(.*?)\¤|(\[URLTITLE=)(.*?)\])/
@Field static final Pattern IMAGE_PATTERN = ~/((\¨)(.*?)\¨|(\[IMAGE=)(.*?)\])/
@Field static final Pattern RETRY_PATTERN = ~/((\©)(\d+)\©|(\[EM\.RETRY=)(\d+)\])/
@Field static final Pattern EM_EXPIRE_PATTERN = ~/((\™)(\d+)\™|(\[EM\.EXPIRE=)(\d+)\])/
// Each tag closes with the delimiter it opened with: a symbol tag with the same symbol, a bracket
// tag with ]. Group 1 is the whole tag; tagValue() reads the value from either form.
@Field static final Pattern EM_POLL_PATTERN = ~/(\[EM\.POLL=(\d+)\])/
@Field static final Pattern EM_CALLBACK_PATTERN = ~/(\[EM\.CALLBACK=(.*?)\])/
@Field static final Pattern TTL_PATTERN = ~/(\[SELFDESTRUCT=(\d+)\])/

// Constants
@Field static final int MIN_RETRY_SECONDS = 30
@Field static final int MAX_EXPIRE_SECONDS = 10800
// Pushover refuses the whole message (HTTP 400) when url or url_title is longer than this
@Field static final int MAX_URL_LENGTH = 512
@Field static final int MAX_URL_TITLE_LENGTH = 100
@Field static final int MAX_MESSAGE_LENGTH = 1024
@Field static final String URL_LEFT_OUT_NOTE = "(link left out: longer than 512 characters)"
@Field static final int DEFAULT_CACHE_TIMEOUT_MS = 30000
// Consecutive emergency-ack poll errors tolerated before giving up (10 * >=30s floor ~= 5 min)
@Field static final int MAX_EMERGENCY_POLL_ERRORS = 10
// Pushover resets every account's quota at 00:00 Central Time on the 1st of each month
@Field static final String QUOTA_RESET_ZONE = "America/Chicago"
// The keys in clear by "<device id>:<setting name>", as [ciphertext, plaintext]: decrypt() costs
// about 350 ms on a C-8 Pro and 830 ms on a C-7, and a send or a device page render needs both keys
@Field static final ConcurrentHashMap<String, List<String>> KEY_CACHE = new ConcurrentHashMap<>()
@Field static final List<String> KEY_SETTINGS = ["apiKey", "userKey"]

def logsOff(){
    log.warn "debug logging disabled..."
    device.updateSetting("logEnable",[value:"false",type:"bool"])
}

def installed() {
    storeKeys()
    initialize()
}

def uninstalled() {
    KEY_SETTINGS.each { KEY_CACHE.remove("${device.id}:${it}".toString()) }
}

def updated() {
    storeKeys()
    initialize()

    if (logEnable) {
        log.info "Enabling Debug Logging for 30 minutes"
        runIn(1800,logsOff)
    } else {
        unschedule(logsOff)
    }

    if (testingEnable) {
        log.info "Testing mode enabled.  Messages will be sent as plain text instead of HTML."
    }
}

def initialize() {
    state.version = version()

    // key tracking (must use atomicState!)
    atomicState.keyFingerprint = ""

    // Separate timestamps and caches for each method
    atomicState.lastDeviceOptionsFetch = 0
    atomicState.lastSoundOptionsFetch = 0
    atomicState.cachedDeviceOptions = null
    atomicState.cachedSoundOptions = null

    // Reset invalid HTML open/close characters to defaults
    if (htmlOpen == null || htmlOpen == '' || htmlOpen =~ /[\s\[\]\\]/) {
        device.updateSetting("htmlOpen", [value: "≤", type: "text"])
    }
    if (htmlClose == null || htmlClose == '' || htmlClose =~ /[\s\[\]\\]/) {
        device.updateSetting("htmlClose", [value: "≥", type: "text"])
    }
}

private boolean keyFormatIsValid() {
    String apiKey = pushoverKey("apiKey")
    String userKey = pushoverKey("userKey")
    return apiKey?.matches('[A-Za-z0-9]{30}') && userKey?.matches('[A-Za-z0-9]{30}')
}

// ---- Keys ---------------------------------------------------------------------------------
// With encryptKeys on, the API and user keys are stored only encrypted (hub key, encrypt()), so
// neither the device page, /device/fullJson, a backup read on another machine nor a screenshot
// shows them. A key typed on the device page is moved there on Save, and by any command if it was
// set another way (after a switch from another driver, say). With encryptKeys off, the keys stay
// in the plain settings other Pushover drivers read, and turning it off writes them back there.

// A key typed on the device page and not yet stored, else the stored one; null when neither
private String pushoverKey(String name) {
    String typed = settings?."${name}"?.toString()?.trim()
    if (typed) return typed
    String cipher = state."${name}Enc"
    if (!cipher) return null
    String cacheKey = "${device.id}:${name}".toString()
    List<String> hit = KEY_CACHE.get(cacheKey)
    if (hit != null && hit[0] == cipher) return hit[1]
    String plain = decrypt(cipher)
    if (!plain) {
        // null: encrypted by another hub, whose key this one lacks (a backup restored onto new hardware)
        log.error "The stored Pushover ${name == 'apiKey' ? 'API' : 'User'} Key cannot be decrypted on this hub (restored from another hub?): enter it again on the device page"
        return null
    }
    KEY_CACHE.put(cacheKey, [cipher, plain])
    return plain
}

// encryptKeys on: moves typed keys into state, encrypted, and removes the settings. Off: writes
// any stored key back to its setting and drops the encrypted copy. Also removes the copies in
// clear that earlier versions kept to detect a key change
private void storeKeys() {
    // Earlier versions wrote these with atomicState; removed through both before state is read,
    // since an atomicState change made after the first state access can be lost when state is saved
    if (atomicState.lastApiKey != null || atomicState.lastUserKey != null) {
        atomicState.remove("lastApiKey")
        atomicState.remove("lastUserKey")
    }
    KEY_SETTINGS.each { String name ->
        String typed = settings?."${name}"?.toString()?.trim()
        if (!encryptKeys) {
            if (state."${name}Enc" == null) return
            // A key typed while turning encryption off wins over the stored one
            String plain = typed ?: pushoverKey(name)
            if (plain && !typed) device.updateSetting(name, [value: plain, type: "text"])
            state.remove("${name}Enc".toString())
            state.remove("${name}Hint".toString())
            KEY_CACHE.remove("${device.id}:${name}".toString())
            return
        }
        if (!typed) return
        String cipher = encrypt(typed)
        state."${name}Enc" = cipher
        state."${name}Hint" = typed.length() > 4 ? typed.substring(typed.length() - 4) : ""
        KEY_CACHE.put("${device.id}:${name}".toString(), [cipher, typed])
        device.removeSetting(name)
    }
    state.remove("lastApiKey")
    state.remove("lastUserKey")
}

// "(stored: ••••abcd)" after a field's title once a key is stored: the last 4 characters let the
// key be matched against pushover.net without showing it
private String storedKeyHint(String name) {
    if (!state."${name}Enc") return ""
    return " (stored: ••••${state."${name}Hint" ?: ''}; enter a new one to replace it)"
}

// Detects a key change without keeping the keys: the first 16 hex digits of a SHA-256
private String keyFingerprint(String apiKey, String userKey) {
    byte[] digest = MessageDigest.getInstance("SHA-256").digest("${apiKey}:${userKey}".toString().getBytes("UTF-8"))
    return digest.encodeHex().toString().substring(0, 16)
}

// Check if keys have changed and handle invalidation of all caches if they have
private boolean checkAndHandleKeyChanges() {
    String fingerprint = keyFingerprint(pushoverKey("apiKey"), pushoverKey("userKey"))
    if (atomicState.keyFingerprint != fingerprint) {
        if (logEnable) log.debug "API keys have changed, invalidating all caches"

        // Record the keys' fingerprint
        atomicState.keyFingerprint = fingerprint

        // Explicitly invalidate all caches
        atomicState.cachedDeviceOptions = null
        atomicState.cachedSoundOptions = null
        atomicState.lastDeviceOptionsFetch = 0
        atomicState.lastSoundOptionsFetch = 0

        return true
    }
    return false
}

def getDeviceOptions(){
    String apiKey = pushoverKey("apiKey")
    String userKey = pushoverKey("userKey")
    if (logEnable) log.debug "Validating Keys and Generating Device List..."

    def deviceOptions = []

    if (keyFormatIsValid()) {
        def postBody = [
            token: apiKey,
            user: userKey,
            device: ""
        ]

        def params = [
            uri: "https://api.pushover.net/1/users/validate.json",
            contentType: "application/json",
            requestContentType: "application/x-www-form-urlencoded",
            body: postBody
        ]

        try{
            httpPost(params){response ->
                if(response.status != 200) {
                    log.error "Received HTTP error ${response.status}. Check your keys!"
                }
                else {
                    deviceOptions = ["ALL"] + response.data.devices.collect { it.toString() }
                    if (logEnable) log.debug "Device list generated: deviceOptions = ${deviceOptions}"
                }
            }
        }
        catch (HttpResponseException e) {
            log.error "getDeviceOptions() - PushOver Server Returned: ${e.message}"
            log.error "getDeviceOptions() - Response body: ${e.response?.data?.errors}"
        }
        catch (Exception e) {
            // Network failure (timeout, DNS, refused or dropped connection): no HTTP status.
            log.error "getDeviceOptions() - PushOver Server unreachable: ${e.message}"
        }
    }
    else {
        log.error "getDeviceOptions() - API key or User key is not properly formatted (30 letters and digits each)!"
    }

    return deviceOptions
}

// Create a cached wrapper for getDeviceOptions()
def getCachedDeviceOptions() {
    // First check if keys have changed (will invalidate all caches if they have)
    checkAndHandleKeyChanges()

    def currentTime = now()
    def cacheTimeout = cacheRefreshInterval != null ? cacheRefreshInterval * 1000 : DEFAULT_CACHE_TIMEOUT_MS

    // Now check if our specific cache needs refreshing
    if (atomicState.cachedDeviceOptions == null ||
        (currentTime - atomicState.lastDeviceOptionsFetch) > cacheTimeout) {

        if (logEnable) log.debug "Device options cache expired, fetching fresh data..."

        // An empty list means the fetch failed: keep what was cached and try again next time
        def fresh = getDeviceOptions()
        if (fresh) {
            atomicState.cachedDeviceOptions = fresh
            atomicState.lastDeviceOptionsFetch = currentTime
            if (logEnable) log.debug "Cache updated with new device options"
        } else if (atomicState.cachedDeviceOptions == null) {
            return fresh
        }
	} else {
        if (logEnable) log.debug "Using cached device options (age=${currentTime - atomicState.lastDeviceOptionsFetch})"
    }

    return atomicState.cachedDeviceOptions
}

def getSoundOptions() {
    String apiKey = pushoverKey("apiKey")
    String userKey = pushoverKey("userKey")
    if (logEnable) log.debug "Generating Notification List..."
    def myOptions =[]
    if (keyFormatIsValid()) {
        try{
            httpGet(uri: "https://api.pushover.net/1/sounds.json?token=${apiKey}"){response ->
                if(response.status != 200) {
                    log.error "Received HTTP error ${response.status}. Check your keys!"
                }
                else {
                    if (logEnable) log.debug "Notification List Generated: ${response.data.sounds}"
                    def mySounds = response.data.sounds
                    mySounds.each {eachSound->
                        myOptions << ["${eachSound.key}":"${eachSound.value}"]
                    }
                }
            }
        }
        catch (HttpResponseException e) {
            log.error "getSoundOptions() - PushOver Server Returned: ${e.message}"
            log.error "getSoundOptions() - Response body: ${e.response?.data?.errors}"
        }
        catch (Exception e) {
            // Network failure (timeout, DNS, refused or dropped connection): no HTTP status.
            log.error "getSoundOptions() - PushOver Server unreachable: ${e.message}"
        }
    }
    else {
        log.error "getSoundOptions() - API key or User key is not properly formatted (30 letters and digits each)!"
    }

    return myOptions
}

def getCachedSoundOptions() {
    // First check if keys have changed (will invalidate all caches if they have)
    checkAndHandleKeyChanges()

    def currentTime = now()
    def cacheTimeout = cacheRefreshInterval != null ? cacheRefreshInterval * 1000 : DEFAULT_CACHE_TIMEOUT_MS

    // Now check if our specific cache needs refreshing
    if (atomicState.cachedSoundOptions == null ||
        (currentTime - atomicState.lastSoundOptionsFetch) > cacheTimeout) {

        if (logEnable) log.debug "Sound options cache expired, fetching fresh data..."

        // An empty list means the fetch failed: keep what was cached and try again next time
        def fresh = getSoundOptions()
        if (fresh) {
            atomicState.cachedSoundOptions = fresh
            atomicState.lastSoundOptionsFetch = currentTime
            if (logEnable) log.debug "Cache updated with new sound options"
        } else if (atomicState.cachedSoundOptions == null) {
            return fresh
        }
    } else {
        if (logEnable) log.debug "Using cached sound options (age=${currentTime - atomicState.lastSoundOptionsFetch})"
    }

    return atomicState.cachedSoundOptions
}

def speak(message, volume = null, voice = null) {
    deviceNotification(message)
}

// The value of a tag matched by one of the paired patterns above, in either its symbol or bracket form
private static String tagValue(java.util.regex.Matcher m) {
    return m.group(3) != null ? m.group(3) : m.group(5)
}

def deviceNotification(message) {
    if (message == null) {
        log.warn "deviceNotification() - No message text; nothing sent"
        return
    }
    storeKeys()
    String apiKey = pushoverKey("apiKey")
    String userKey = pushoverKey("userKey")

    def customPriority = null
    def customTitle = null
    def customSound = null
    def customDevice = null
    def customUrl = null
    def customUrlTitle = null
    def customImageUrl = null
    def customRetry = null
    def customExpire = null
    def customTTL = null
    def customEmPollInterval = null
    def customEmCallbackUrl = null
    def imageData = null
    def html = "0"
    def rawMessage = message

    if (logEnable) log.debug "Pushover driver raw message: ${rawMessage}"

    // Message priority
    if(message.startsWith("[S]")){
        customPriority = "-2"
        message = message.minus("[S]")
    }
    if(message.startsWith("[L]")){
        customPriority = "-1"
        message = message.minus("[L]")
    }
    if(message.startsWith("[N]")){
        customPriority = "0"
        message = message.minus("[N]")
    }
    if(message.startsWith("[H]")){
        customPriority = "1"
        message = message.minus("[H]")
    }
    if(message.startsWith("[E]")){
        customPriority = "2"
        message = message.minus("[E]")
    }
    if(customPriority){
    	priority = customPriority
    	if (logEnable) log.debug "Pushover processed priority (${priority}): ${message}"
    }

    // After a 429 (monthly quota used up), nothing is sent until the reset
    if (quotaHeld()) return

    // HTML processing - OPTIMIZATION: Chained replace operations
    if(message.contains("[HTML]")){
        html = "1"
        // Guard against null/blank custom HTML chars (e.g. preference never persisted) —
        // String.replace(null,..) throws NPE, and replace("",..) corrupts the message.
        String openChar = htmlOpen ?: "≤"
        String closeChar = htmlClose ?: "≥"
        message = message.minus("[HTML]")
                         .replace("[OPEN]", "<")
                         .replace("[CLOSE]", ">")
                         .replace(openChar, "<")
                         .replace(closeChar, ">")
        if (logEnable) log.debug "Pushover processed HTML: ${message}"
    }

    // OPTIMIZATION: Using pre-compiled patterns
    def matcher

    // Title
    if((matcher = TITLE_PATTERN.matcher(message)).find()){
        message = message.minus(matcher.group(1)).trim()
    	customTitle = tagValue(matcher)
        if(customTitle) {
            title = customTitle
            if (logEnable) log.debug "Pushover processed title (${title}): ${message}"
        }
    }

    // Sound - two patterns for different formats to protect against greedy matches when using
    // a font color AND a sound, resulting in the cutting off a message
    if((matcher = SOUND_PATTERN.matcher(message)).find()){
        if (logEnable) log.debug "matcher = ${matcher}"
        message = message.minus(matcher.group(0)).trim()
        customSound = matcher.group(1).toLowerCase()
    } else if ((matcher = SOUND_BRACKET_PATTERN.matcher(message)).find()) {
        message = message.minus(matcher.group(0)).trim()
        customSound = matcher.group(1).toLowerCase()
    }
    if(customSound) {
        sound = customSound
        if (logEnable) log.debug "Pushover processed sound (${sound}): ${message}"
    }

    // Device
    if((matcher = DEVICE_PATTERN.matcher(message)).find()){
        message = message.minus(matcher.group(1)).trim()
        customDevice = tagValue(matcher).toLowerCase()
        if(customDevice) {
            deviceName = customDevice
            if (logEnable) log.debug "Pushover processed device (${deviceName}): ${message}"
        }
    }

    // URL
    if((matcher = URL_PATTERN.matcher(message)).find()){
        message = message.minus(matcher.group(1)).trim()
        customUrl = tagValue(matcher)
        if(customUrl) {
            url = customUrl
            if (logEnable) log.debug "Pushover processed URL (${url}): ${message}"
        }
    }

    // URL title
    if((matcher = URLTITLE_PATTERN.matcher(message)).find()){
        message = message.minus(matcher.group(1)).trim()
        customUrlTitle = tagValue(matcher)
        if(customUrlTitle) {
            urlTitle = customUrlTitle
            if (logEnable) log.debug "Pushover processed URL Title (${urlTitle}): ${message}"
        }
    }

    // Image
    if((matcher = IMAGE_PATTERN.matcher(message)).find()){
        message = message.minus(matcher.group(1)).trim()
        customImageUrl = tagValue(matcher)
        if(customImageUrl) {
            imageUrl = customImageUrl
            if (logEnable) log.debug "Pushover processed image (${imageUrl}): ${message}"
        }
    }

    // Retrieve image
    if (imageUrl) {
        if (logEnable) log.debug "Getting Notification Image"
        try {
            httpGet("${imageUrl}") { response ->
                if (response.data instanceof InputStream) {
                    imageData = response.data
                    if (logEnable) log.debug "Notification Image Received (${imageData.available()})"
                } else {
                    // JSON, HTML or text is parsed by the hub and is no image: send the text alone.
                    log.warn "Notification image URL did not return an image (${response.contentType}); sending without it"
                }
            }
        } catch (Exception e) {
            log.warn "Error retrieving notification image: ${e.message}"
        }
    }

    // Emergency retry, expire, poll and callback: removed from the text whatever the priority,
    // used only for an emergency message
    if((matcher = RETRY_PATTERN.matcher(message)).find()){
        message = message.minus(matcher.group(1)).trim()
        customRetry = tagValue(matcher)
        if(customRetry && priority == "2"){
            retry = customRetry
            if (retry.toInteger() < MIN_RETRY_SECONDS) retry = MIN_RETRY_SECONDS
            if (logEnable) log.debug "Pushover processed emergency retry (${retry}): ${message}"
        }
    }

    if((matcher = EM_EXPIRE_PATTERN.matcher(message)).find()){
        message = message.minus(matcher.group(1)).trim()
        customExpire = tagValue(matcher)
        if(customExpire && priority == "2"){
            expire = customExpire
            if (expire.toInteger() < MIN_RETRY_SECONDS) expire = MIN_RETRY_SECONDS
            if (expire.toInteger() > MAX_EXPIRE_SECONDS) expire = MAX_EXPIRE_SECONDS
            if (logEnable) log.debug "Pushover processed emergency expire (${expire}): ${message}"
        }
    }

    // Emergency acknowledgement poll interval override
    if((matcher = EM_POLL_PATTERN.matcher(message)).find()){
        message = message.minus("${matcher[0][1]}").trim()
        customEmPollInterval = matcher[0][2]
        if(customEmPollInterval && priority == "2"){
            emPollInterval = customEmPollInterval.toInteger()
            if (emPollInterval > 0 && emPollInterval < 30){ emPollInterval = 30 }
            if (emPollInterval > 300){ emPollInterval = 300 }
            if (logEnable) log.debug "Pushover processed emergency poll interval (${emPollInterval}): " + message
        }
    }

    // Emergency acknowledgement callback URL override
    if((matcher = EM_CALLBACK_PATTERN.matcher(message)).find()){
        message = message.minus("${matcher[0][1]}").trim()
        customEmCallbackUrl = matcher[0][2]
        if(customEmCallbackUrl && priority == "2"){
            emCallbackUrl = customEmCallbackUrl
            if (logEnable) log.debug "Pushover processed emergency callback URL (${emCallbackUrl}): " + message
        }
    }

    // TTL Time to Live: removed from the text whatever the priority, not used for an emergency message
    if((matcher = TTL_PATTERN.matcher(message)).find()){
        message = message.minus(matcher.group(1)).trim()
        customTTL = matcher.group(2)
        if(customTTL && priority != "2"){
            ttl = customTTL.toInteger()
            if (logEnable) log.debug "Pushover processed TTL (${ttl}): ${message}"
        }
    }

    // Newline -> HTML line break
    if (message.indexOf("\\n") > -1) {
        message = message.replace("\\n", "<br>")
        html = "1"
        if (logEnable) log.debug "Pushover processed newlines: ${message}"
    }

    // Testing mode
    if (testingEnable) {
        html = "0"
        if (logEnable) log.debug "Testing mode is ON. Message and any HTML tags will be sent in plain text."
    }

    // Pushover refuses a url over 512 characters, and a cut URL would point somewhere else: the link
    // goes into the message when it fits, otherwise a note says it was left out
    if (url && url.length() > MAX_URL_LENGTH) {
        String link
        if (html == "1") {
            String linkText = urlTitle ?: url
            link = """<br><a href="${url.replace('"', '%22')}">${linkText.replace('<', '&lt;').replace('>', '&gt;')}</a>"""
        } else {
            link = "\n" + (urlTitle ? "${urlTitle}: " : "") + url
        }
        if (message.length() + link.length() <= MAX_MESSAGE_LENGTH) {
            message = message + link
            log.warn "deviceNotification() - URL longer than ${MAX_URL_LENGTH} characters moved into the message"
        } else {
            String note = (html == "1" ? "<br>" : "\n") + URL_LEFT_OUT_NOTE
            message = message.take(MAX_MESSAGE_LENGTH - note.length()) + note
            log.warn "deviceNotification() - URL longer than ${MAX_URL_LENGTH} characters left out: it does not fit in the message"
        }
        url = null
        urlTitle = null
    }
    if (urlTitle && urlTitle.length() > MAX_URL_TITLE_LENGTH) {
        log.warn "deviceNotification() - URL title shortened to ${MAX_URL_TITLE_LENGTH} characters"
        urlTitle = urlTitle.substring(0, MAX_URL_TITLE_LENGTH)
    }

    // OPTIMIZATION: Use StringBuilder for HTTP body construction
    def postBodyBuilder = new StringBuilder("""----d29vZHNieQ==\r\nContent-Disposition: form-data; name="user"\r\n\r\n$userKey\r\n----d29vZHNieQ==\r\nContent-Disposition: form-data; name="token"\r\n\r\n$apiKey\r\n----d29vZHNieQ==\r\n""")

    if (title) {
        postBodyBuilder.append("""Content-Disposition: form-data; name="title"\r\n\r\n${title}\r\n----d29vZHNieQ==\r\n""")
    }
    if (url) {
        postBodyBuilder.append("""Content-Disposition: form-data; name="url"\r\n\r\n${url}\r\n----d29vZHNieQ==\r\n""")
    }
    if (urlTitle) {
        postBodyBuilder.append("""Content-Disposition: form-data; name="url_title"\r\n\r\n${urlTitle}\r\n----d29vZHNieQ==\r\n""")
    }
    if ("ALL".equalsIgnoreCase(deviceName as String)) deviceName = null
    if (deviceName) {
        postBodyBuilder.append("""Content-Disposition: form-data; name="device"\r\n\r\n${deviceName}\r\n----d29vZHNieQ==\r\n""")
    }
    if (sound) {
        postBodyBuilder.append("""Content-Disposition: form-data; name="sound"\r\n\r\n${sound}\r\n----d29vZHNieQ==\r\n""")
    }
    if (priority) {
        postBodyBuilder.append("""Content-Disposition: form-data; name="priority"\r\n\r\n${priority}\r\n----d29vZHNieQ==\r\n""")
    }
    // Emergency-only parameters: retry, expire, callback
    if (priority == "2") {
        // Pushover REQUIRES both retry and expire for priority=2.  Fall back to the
        // documented defaults if the value is blank/unset (e.g. the preference was never
        // persisted), otherwise the request is rejected with HTTP 400 "expire must be
        // supplied with priority=2".  Values are clamped to Pushover's accepted range.
        int emRetry = (retry ?: 60) as int
        if (emRetry < MIN_RETRY_SECONDS) emRetry = MIN_RETRY_SECONDS
        postBodyBuilder.append("""Content-Disposition: form-data; name="retry"\r\n\r\n${emRetry}\r\n----d29vZHNieQ==\r\n""")

        int emExpire = (expire ?: 900) as int
        if (emExpire < MIN_RETRY_SECONDS) emExpire = MIN_RETRY_SECONDS
        if (emExpire > MAX_EXPIRE_SECONDS) emExpire = MAX_EXPIRE_SECONDS
        postBodyBuilder.append("""Content-Disposition: form-data; name="expire"\r\n\r\n${emExpire}\r\n----d29vZHNieQ==\r\n""")
        if (emCallbackUrl) {
            postBodyBuilder.append("""Content-Disposition: form-data; name="callback"\r\n\r\n${emCallbackUrl}\r\n----d29vZHNieQ==\r\n""")
        }
        if (ttl) {
            log.warn "deviceNotification() - TTL/SELFDESTRUCT ignored for Emergency priority messages"
        }
    } else {
        // Non-emergency parameter: ttl
        if (ttl) {
            postBodyBuilder.append("""Content-Disposition: form-data; name="ttl"\r\n\r\n${ttl}\r\n----d29vZHNieQ==\r\n""")
        }
        if (emCallbackUrl) {
            log.warn "deviceNotification() - Callback URL ignored for non-Emergency priority messages"
        }
    }
    if (html == "1") {
        postBodyBuilder.append("""Content-Disposition: form-data; name="html"\r\n\r\n${html}\r\n----d29vZHNieQ==\r\n""")
    }
    if (message == "") message = Character.toString((char) 128)

    postBodyBuilder.append("""Content-Disposition: form-data; name="message"\r\n\r\n${message}\r\n----d29vZHNieQ==\r\n""")

    def postBodyTop
    def postBodyBottom
    if (imageData) {
        postBodyBuilder.append("""Content-Disposition: form-data; name="attachment"; filename="image.jpg"\r\nContent-Type: image/jpeg\r\n\r\n""")
        postBodyTop = postBodyBuilder.toString()
        postBodyBottom = """\r\n----d29vZHNieQ==--"""
    } else {
        // No attachment: the delimiter after the message becomes the closing one, so the body
        // does not end with an empty part that has no headers.
        postBodyTop = postBodyBuilder.toString()
        postBodyTop = postBodyTop.substring(0, postBodyTop.length() - 2)
        postBodyBottom = """--"""
    }

    if (logEnable) log.debug "Pushover final message: ${message}"

    byte[] postBodyTopArr = postBodyTop.getBytes("UTF-8")
    byte[] postBodyBottomArr = postBodyBottom.getBytes("UTF-8")

    ByteArrayOutputStream postBodyOutputStream = new ByteArrayOutputStream()
    postBodyOutputStream.write(postBodyTopArr)

    if (imageData) {
        def bSize = imageData.available()
        byte[] imageArr = new byte[bSize]
        imageData.read(imageArr, 0, bSize)
        postBodyOutputStream.write(imageArr)
    }

    postBodyOutputStream.write(postBodyBottomArr)
    byte[] postBody = postBodyOutputStream.toByteArray()

    def params = [
	    requestContentType: "application/octet-stream",
        headers: ["content-type": "multipart/form-data; boundary=\"--d29vZHNieQ==\""],
    	uri: "https://api.pushover.net/1/messages.json",
    	body: postBody
    ]

    if (keyFormatIsValid()) {
        try {
            httpPost(params) { response ->
                updateLimits(response.headers)
                if(response.status != 200) {
                    log.error "Received HTTP error ${response.status}. Check your keys!"
                }
                else {
                    if (logEnable) log.debug "Msg sent to Pushover server"

                    sendEvent(name:"notificationText", value: rawMessage, descriptionText:"Msg sent to Pushover server", isStateChange: true)

                    // For Emergency messages, always capture receipt; optionally start polling
                    if (priority == "2" && response.data.receipt) {
                        if (state.emergencyReceipt) {
                            if (logEnable) log.debug "New Emergency message sent while still tracking receipt ${state.emergencyReceipt} — replacing"
                            unschedule("checkEmergencyReceipt")
                        }
                        state.emergencyReceipt = response.data.receipt
                        state.emergencyPollErrors = 0
                        sendEvent(name:"emergencyAck", value: "pending", descriptionText:"Emergency message sent, awaiting acknowledgement", isStateChange: true)
                        if (logEnable) log.debug "Emergency receipt: ${response.data.receipt}"

                        def pollInterval = emPollInterval != null ? emPollInterval.toInteger() : 0
                        if (pollInterval > 0) {
                            if (pollInterval < 30) pollInterval = 30
                            state.emergencyPollInterval = pollInterval
                            if (logEnable) log.debug "Polling for acknowledgement every ${pollInterval}s"
                            runIn(pollInterval, "checkEmergencyReceipt")
                        } else {
                            state.emergencyPollInterval = null
                        }
                    }
                }
            }
        }
        catch (HttpResponseException e) {
            updateLimits(e.response?.headers)
            log.error "deviceNotification() - PushOver Server Returned: ${e.message}"
            log.error "deviceNotification() - Response body: ${e.response?.data?.errors}"
            // Pushover documents a 429 only as the account's quota used up, and asks clients not
            // to repeat a 4xx: hold every send until the reset
            if (e.statusCode == 429) holdForQuota()
        }
        catch (Exception e) {
            // Network failure (timeout, DNS, refused or dropped connection): no HTTP status.
            log.error "deviceNotification() - PushOver Server unreachable: ${e.message}"
        }
    }
    else {
        log.error "deviceNotification() - API key or User key is not properly formatted (30 letters and digits each)!"
		return
    }
}

// Every messages.json reply that reaches the account carries the account-wide limit figures in
// X-Limit-App-Limit, X-Limit-App-Remaining and X-Limit-App-Reset; replies refused earlier (bad
// token, invalid field) carry none, and those leave the attributes as they are.
private void updateLimits(headers) {
    if (headers == null) return
    def limit = headers."X-Limit-App-Limit"
    def remaining = headers."X-Limit-App-Remaining"
    def reset = headers."X-Limit-App-Reset"
    if (limit == null || remaining == null || reset == null) return
    try {
        setLimits(limit as Long, remaining as Long, reset as Long)
    } catch (NumberFormatException e) {
        if (logEnable) log.debug "Ignoring unreadable limit headers: ${limit}, ${remaining}, ${reset}"
    }
}

private void setLimits(limit, remaining, reset) {
    sendEvent(name:"messageLimit", value: "${limit}")
    sendEvent(name:"messagesRemaining", value: "${remaining}")
    sendEvent(name:"limitReset", value: "${reset}")
    sendEvent(name:"limitResetDate", value: new SimpleDateFormat(LIMIT_DATE_FORMAT).format(new Date(((long) reset) * 1000)))
    state.quotaReset = reset as Long
    // Messages left (getMsgLimits after a plan change, say) lift a hold
    if ((remaining as long) > 0) state.remove("quotaHoldUntil")
}

// Whether sends are held after a 429; the first held-back message of a hold logs a warning
private boolean quotaHeld() {
    Long until = state.quotaHoldUntil as Long
    if (until == null) return false
    if (now() >= until) {
        state.remove("quotaHoldUntil")
        return false
    }
    if (logEnable) log.debug "deviceNotification() - Message not sent: the monthly quota is used up"
    return true
}

// Holds sends until the reset in the last limit headers, else the next 1st at 00:00 Central Time
private void holdForQuota() {
    Long reset = state.quotaReset as Long
    long until = (reset != null && reset * 1000 > now()) ? reset * 1000 : nextQuotaReset()
    state.quotaHoldUntil = until
    log.warn "deviceNotification() - Pushover answered 429 (monthly quota used up); nothing is sent until " +
             new SimpleDateFormat(LIMIT_DATE_FORMAT).format(new Date(until)) + ", or until getMsgLimits shows messages left"
}

private long nextQuotaReset() {
    Calendar c = Calendar.getInstance(TimeZone.getTimeZone(QUOTA_RESET_ZONE))
    c.setTimeInMillis(now())
    c.set(Calendar.DAY_OF_MONTH, 1)
    c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
    c.add(Calendar.MONTH, 1)
    return c.getTimeInMillis()
}

def getMsgLimits() {
    storeKeys()
    String apiKey = pushoverKey("apiKey")
    String userKey = pushoverKey("userKey")

    if (keyFormatIsValid()) {

        if (logEnable) log.debug "getMsgLimits() - Sending GET request: https://api.pushover.net/1/apps/limits.json?token=...${apiKey.substring(25,30)}"

	    def uri = "https://api.pushover.net/1/apps/limits.json?token=${apiKey}"

        try {
            httpGet(uri) { response ->
                if(response.status != 200) {
                    log.error "Received HTTP error ${response.status}. Check your keys!"
                }
                else {
        	        if (logEnable) log.debug "${response.data}"
                    setLimits(response.data.limit, response.data.remaining, response.data.reset)
                    sendEvent(name:"limitLastUpdated", value: new SimpleDateFormat(LIMIT_DATE_FORMAT).format(new Date()))
                }
            }
        } catch (HttpResponseException e) {
            log.error "getMsgLimits() - PushOver Server Returned: ${e.message}"
            log.error "getMsgLimits() - Response body: ${e.response?.data?.errors}"
        }
        catch (Exception e) {
            // Network failure (timeout, DNS, refused or dropped connection): no HTTP status.
            log.error "getMsgLimits() - PushOver Server unreachable: ${e.message}"
        }
    }
    else {
        log.error "getMsgLimits() - API key or User key is not properly formatted (30 letters and digits each)!"
		return
    }
}

// Decide what the emergency-ack poller should do next, given the poll outcome.
// Pure (no side effects) so it can be unit-tested. Returns one of:
//   "acknowledged" | "expired" | "retry" | "stop"
// httpStatus is null for transport-level errors (timeout, connection refused).
// A 404 means the receipt is gone/invalid -> terminal. Other errors (5xx, 429,
// transport) are transient -> retry until errorCount reaches maxErrors.
private String emergencyPollAction(Integer httpStatus, acknowledged, expired, int errorCount, int maxErrors) {
    if (httpStatus == 200) {
        if (acknowledged == 1) return "acknowledged"
        if (expired == 1) return "expired"
        return "retry"
    }
    if (httpStatus == 404) return "stop"
    return errorCount >= maxErrors ? "stop" : "retry"
}

private void clearEmergencyTracking() {
    state.emergencyReceipt = null
    state.emergencyPollInterval = null
    state.emergencyPollErrors = 0
    unschedule("checkEmergencyReceipt")
}

def checkEmergencyReceipt() {
    storeKeys()
    String apiKey = pushoverKey("apiKey")
    String userKey = pushoverKey("userKey")
    def receipt = state.emergencyReceipt
    if (!receipt) {
        if (logEnable) log.debug "checkEmergencyReceipt() - No receipt to check"
        return
    }

    def uri = "https://api.pushover.net/1/receipts/${receipt}.json?token=${apiKey}"

    Integer httpStatus = null
    def acknowledged = null
    def expired = null
    def ackBy = "unknown device"
    int errorCount = (state.emergencyPollErrors ?: 0) as int

    try {
        httpGet(uri) { response ->
            httpStatus = response.status
            def data = response.data
            acknowledged = data?.acknowledged
            expired = data?.expired
            ackBy = data?.acknowledged_by_device ?: "unknown device"
            if (logEnable) log.debug "checkEmergencyReceipt() - status=${httpStatus}, acknowledged=${acknowledged}, expired=${expired}"
        }
    } catch (HttpResponseException e) {
        httpStatus = e.statusCode
        errorCount++
        log.warn "checkEmergencyReceipt() - HTTP error #${errorCount} (${httpStatus}): ${e.message}"
    } catch (Exception e) {
        // Transport-level failure (timeout, connection refused) — no HTTP status.
        httpStatus = null
        errorCount++
        log.warn "checkEmergencyReceipt() - poll error #${errorCount}: ${e.message}"
    }

    String action = emergencyPollAction(httpStatus, acknowledged, expired, errorCount, MAX_EMERGENCY_POLL_ERRORS)

    switch (action) {
        case "acknowledged":
            if (logEnable) log.debug "Emergency message acknowledged by ${ackBy}"
            sendEvent(name:"emergencyAck", value: "acknowledged", descriptionText:"Emergency acknowledged by ${ackBy}", isStateChange: true)
            clearEmergencyTracking()
            break

        case "expired":
            if (logEnable) log.debug "Emergency message expired without acknowledgement"
            sendEvent(name:"emergencyAck", value: "expired", descriptionText:"Emergency expired without acknowledgement", isStateChange: true)
            clearEmergencyTracking()
            break

        case "stop":
            // Receipt is gone (404) or we hit the consecutive-error cap. Stop polling,
            // but keep state.emergencyReceipt so the user can still cancel/check manually.
            log.warn "checkEmergencyReceipt() - giving up automatic polling (status=${httpStatus}, errors=${errorCount}); receipt ${receipt} retained for manual cancel"
            sendEvent(name:"emergencyAck", value: "error", descriptionText:"Emergency ack polling failed (status=${httpStatus})", isStateChange: true)
            state.emergencyPollErrors = 0
            unschedule("checkEmergencyReceipt")
            break

        default: // "retry"
            // A clean (200) poll resets the consecutive-error streak.
            if (httpStatus == 200) errorCount = 0
            state.emergencyPollErrors = errorCount
            def pollInterval = state.emergencyPollInterval ?: 30
            if (pollInterval < 30) pollInterval = 30
            if (logEnable) log.debug "checkEmergencyReceipt() - not yet acknowledged, polling again in ${pollInterval}s (errors=${errorCount})"
            runIn(pollInterval, "checkEmergencyReceipt")
            break
    }
}

def cancelEmergencyMessage() {
    storeKeys()
    String apiKey = pushoverKey("apiKey")
    String userKey = pushoverKey("userKey")
    def receipt = state.emergencyReceipt
    if (!receipt) {
        log.warn "cancelEmergencyMessage() - No emergency receipt found in state"
        return
    }

    if (!keyFormatIsValid()) {
        log.error "cancelEmergencyMessage() - API key or User key is not properly formatted (30 letters and digits each)!"
        return
    }

    def postBody = [token: apiKey]

    def params = [
        uri: "https://api.pushover.net/1/receipts/${receipt}/cancel.json",
        contentType: "application/json",
        requestContentType: "application/x-www-form-urlencoded",
        body: postBody
    ]

    try {
        httpPost(params) { response ->
            if (response.status != 200) {
                log.error "cancelEmergencyMessage() - Received HTTP error ${response.status}"
                return
            }
            if (logEnable) log.debug "cancelEmergencyMessage() - Emergency message cancelled successfully (receipt: ${receipt})"
            sendEvent(name:"emergencyAck", value: "cancelled", descriptionText:"Emergency message cancelled by user", isStateChange: true)
            clearEmergencyTracking()
        }
    } catch (HttpResponseException e) {
        log.error "cancelEmergencyMessage() - PushOver Server Returned: ${e.message}"
        log.error "cancelEmergencyMessage() - Response body: ${e.response?.data?.errors}"
    }
    catch (Exception e) {
        // Network failure (timeout, DNS, refused or dropped connection): no HTTP status.
        log.error "cancelEmergencyMessage() - PushOver Server unreachable: ${e.message}"
    }
}
