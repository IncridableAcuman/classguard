package screen

import (
	"bytes"
	"image"
	"image/jpeg"
)

const (
	// MaxWidth bounds the width of a picture; wider screens are scaled down.
	MaxWidth = 1280
	// Quality of the JPEG pictures.
	Quality = 55
)

// encode scales a top-down BGRA picture to at most MaxWidth (nearest pixel) and encodes it as JPEG.
func encode(bgra []byte, width, height int) ([]byte, error) {
	outW, outH := width, height
	if outW > MaxWidth {
		outW, outH = MaxWidth, height*MaxWidth/width
	}
	img := image.NewRGBA(image.Rect(0, 0, outW, outH))
	for oy := 0; oy < outH; oy++ {
		sy := oy * height / outH
		for ox := 0; ox < outW; ox++ {
			sx := ox * width / outW
			s := (sy*width + sx) * 4
			d := oy*img.Stride + ox*4
			img.Pix[d], img.Pix[d+1], img.Pix[d+2], img.Pix[d+3] = bgra[s+2], bgra[s+1], bgra[s], 255
		}
	}
	var buf bytes.Buffer
	if err := jpeg.Encode(&buf, img, &jpeg.Options{Quality: Quality}); err != nil {
		return nil, err
	}
	return buf.Bytes(), nil
}
