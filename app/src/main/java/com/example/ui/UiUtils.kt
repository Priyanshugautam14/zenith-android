package com.example.ui

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

fun parseMarkdown(text: String): AnnotatedString {
    return buildAnnotatedString {
        // 1. Pre-process: Replace markdown bullet points with actual bullet characters
        // This handles cases like "* " or "- " at the start of a line
        val bulletRegex = Regex("""^(\s*)[*-]\s+""", RegexOption.MULTILINE)
        val bulletCleaned = text.replace(bulletRegex, "$1• ")
        
        // 2. Parse Bold: **text**
        val boldRegex = Regex("""\*\*(.*?)\*\*""")
        
        var lastIndex = 0
        boldRegex.findAll(bulletCleaned).forEach { matchResult ->
            // Append text before the match
            append(bulletCleaned.substring(lastIndex, matchResult.range.first))
            
            // Append the bold text
            withStyle(style = SpanStyle(fontWeight = FontWeight.Bold)) {
                append(matchResult.groupValues[1])
            }
            
            lastIndex = matchResult.range.last + 1
        }
        
        // Append remaining text
        if (lastIndex < bulletCleaned.length) {
            append(bulletCleaned.substring(lastIndex))
        }
    }
}
