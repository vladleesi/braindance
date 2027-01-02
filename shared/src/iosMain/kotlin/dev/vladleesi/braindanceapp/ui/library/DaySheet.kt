// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.datetime.LocalDate
import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarIdentifierGregorian
import platform.Foundation.NSDate
import platform.Foundation.NSTimeZone
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.timeZoneForSecondsFromGMT
import platform.UIKit.NSLayoutConstraint
import platform.UIKit.UIAction
import platform.UIKit.UIAdaptivePresentationControllerDelegateProtocol
import platform.UIKit.UIBarButtonItem
import platform.UIKit.UIColor
import platform.UIKit.UIDatePicker
import platform.UIKit.UIDatePickerMode
import platform.UIKit.UIDatePickerStyle
import platform.UIKit.UINavigationController
import platform.UIKit.UIPresentationController
import platform.UIKit.UIViewController
import platform.UIKit.navigationItem
import platform.UIKit.presentationController
import platform.UIKit.systemBackgroundColor
import platform.darwin.NSObject

private const val MILLIS_PER_SECOND = 1000.0

/**
 * A calendar under a bar with Cancel and Done. The calendar counts in UTC, as [toPickerMillis] does. [onDismiss] runs
 * once, however the sheet goes: a button, a swipe, or [close].
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class DaySheet(
    words: DaySheetWords,
    request: DayRequest,
    private val onPick: (LocalDate) -> Unit,
    private val onDismiss: () -> Unit,
) {
    val picker: UIDatePicker =
        UIDatePicker().apply {
            datePickerMode = UIDatePickerMode.UIDatePickerModeDate
            preferredDatePickerStyle = UIDatePickerStyle.UIDatePickerStyleInline
            calendar = NSCalendar(calendarIdentifier = NSCalendarIdentifierGregorian)
            timeZone = NSTimeZone.timeZoneForSecondsFromGMT(0)
            minimumDate = request.earliest.toNSDate()
            maximumDate = request.latest.toNSDate()
            date = (request.selected ?: request.latest).toNSDate()
        }

    private var isOver = false

    // The presentation controller does not keep its delegate, so the sheet does.
    private val swiped =
        object : NSObject(), UIAdaptivePresentationControllerDelegateProtocol {
            override fun presentationControllerDidDismiss(presentationController: UIPresentationController) = over()
        }

    val controller: UIViewController = UINavigationController(rootViewController = content(request.title, words))

    init {
        controller.presentationController?.delegate = swiped
    }

    /** Takes the day the calendar shows, and closes. */
    fun done() {
        onPick(pickerDay((picker.date.timeIntervalSince1970 * MILLIS_PER_SECOND).toLong()))
        close()
    }

    fun close() {
        controller.presentingViewController?.dismissViewControllerAnimated(true, completion = null)
        over()
    }

    private fun over() {
        if (isOver) return
        isOver = true
        onDismiss()
    }

    private fun content(
        title: String,
        words: DaySheetWords,
    ): UIViewController {
        val content = UIViewController()
        content.title = title
        content.view.backgroundColor = UIColor.systemBackgroundColor
        picker.translatesAutoresizingMaskIntoConstraints = false
        content.view.addSubview(picker)
        val edges = content.view.safeAreaLayoutGuide
        NSLayoutConstraint.activateConstraints(
            listOf(
                picker.topAnchor.constraintEqualToAnchor(edges.topAnchor),
                picker.centerXAnchor.constraintEqualToAnchor(edges.centerXAnchor),
                picker.widthAnchor.constraintLessThanOrEqualToAnchor(edges.widthAnchor),
            ),
        )
        content.navigationItem.leftBarButtonItem = barButton(words.cancel) { close() }
        content.navigationItem.rightBarButtonItem = barButton(words.done) { done() }
        return content
    }

    private fun barButton(
        title: String,
        action: () -> Unit,
    ) = UIBarButtonItem(
        primaryAction = UIAction.actionWithTitle(title, image = null, identifier = null) { _ -> action() },
    )

    private fun LocalDate.toNSDate(): NSDate =
        NSDate.dateWithTimeIntervalSince1970(toPickerMillis() / MILLIS_PER_SECOND)
}
